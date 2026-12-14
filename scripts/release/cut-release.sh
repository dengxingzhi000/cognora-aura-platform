#!/usr/bin/env bash
# Cut a release: bump every Maven module, commit, tag and push.
#
# The only supported way to change the project version. Runs
# versions-maven-plugin across the whole reactor (com.scm.parent aggregates
# bom + platform + scm + ecom + lms), re-verifies the result with
# scripts/ci/check_release_version.py, then commits, tags and pushes.
#
# Pushing the tag starts .github/workflows/release-docker.yml, whose release
# gate refuses to build unless the tag is on master, CI is green for that
# commit, and every pom.xml declares the tag version. This script does not
# bypass that gate.
#
# Usage: scripts/release/cut-release.sh 2.6.0 [--skip-ci-check]
set -euo pipefail

fail() {
    printf 'ERROR: %s\n' "$1" >&2
    exit 1
}

version="${1:-}"
skip_ci_check="${2:-}"

case "$version" in
    ''|*[!0-9A-Za-z.-]*) fail "Usage: $0 <x.y.z[-rc.n]> [--skip-ci-check]" ;;
esac
if ! [[ "$version" =~ ^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(-[0-9A-Za-z.-]+)?$ ]]; then
    fail "Version must be semver without the v prefix, e.g. 2.6.0 or 2.6.0-rc.1 (got '$version')"
fi

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$repo_root"

if command -v mvn >/dev/null 2>&1; then
    mvn_cmd="mvn"
elif [[ -x "./mvnw" ]]; then
    mvn_cmd="./mvnw"
else
    fail "Neither mvn nor ./mvnw is available"
fi

branch="$(git rev-parse --abbrev-ref HEAD)"
[[ "$branch" == "master" ]] || fail "Releases are cut from master (current branch: $branch)"

[[ -z "$(git status --porcelain --untracked-files=no)" ]] \
    || fail "Working tree has uncommitted tracked changes; commit or stash them first"

echo "==> Fetch origin/master and tags"
git fetch origin master --tags --prune

if git rev-parse -q --verify "refs/tags/v$version" >/dev/null; then
    fail "Tag v$version already exists; tags are immutable, pick the next version"
fi

ahead="$(git rev-list --count origin/master..HEAD)"
behind="$(git rev-list --count HEAD..origin/master)"
[[ "$ahead" == "0" && "$behind" == "0" ]] \
    || fail "Local master is not identical to origin/master (ahead=$ahead, behind=$behind)"

if [[ "$version" != *-* ]]; then
    latest_tag="$(git tag --list 'v*' --sort=-v:refname | head -n 1)"
    if [[ "$latest_tag" =~ ^v([0-9]+\.[0-9]+\.[0-9]+)$ ]]; then
        latest="${BASH_REMATCH[1]}"
        highest="$(printf '%s\n%s\n' "$latest" "$version" | sort -V | tail -n 1)"
        [[ "$highest" == "$version" ]] \
            || fail "Version $version must be greater than the latest tag v$latest"
    fi
fi

if [[ "$skip_ci_check" != "--skip-ci-check" ]]; then
    command -v gh >/dev/null 2>&1 \
        || fail "GitHub CLI (gh) is required for the CI pre-check; install it or pass --skip-ci-check"
    repo="$(gh repo view --json nameWithOwner --jq .nameWithOwner)"
    sha="$(git rev-parse HEAD)"
    run="$(gh api "repos/$repo/actions/workflows/maven-build.yml/runs?head_sha=$sha&per_page=1" \
        --jq '.workflow_runs[0] // empty | "\(.status) \(.conclusion)"')"
    [[ -n "$run" ]] || fail "No CI run found for $sha. Push to master and wait for 'SCM Platform CI/CD' first"
    status="${run%% *}"
    conclusion="${run#* }"
    [[ "$status" == "completed" && ( "$conclusion" == "success" || "$conclusion" == "skipped" ) ]] \
        || fail "CI for $sha is '$run'; a release tag must point at a green master commit"
    echo "CI pre-check: $run"
fi

echo "==> Bump all modules to $version"
"$mvn_cmd" -B -q versions:set "-DnewVersion=$version" -DprocessAllModules=true \
    -DgenerateBackupPoms=false -f com.scm.parent/pom.xml

mapfile -t changed < <(git diff --name-only)
[[ "${#changed[@]}" -gt 0 ]] || fail "versions:set changed nothing (project is already at $version?)"
for path in "${changed[@]}"; do
    [[ "$path" =~ (^|/)pom\.xml$ ]] || fail "versions:set touched a non-pom file: $path"
done

echo "==> Verify pom version consistency"
python3 scripts/ci/check_release_version.py --expected "$version"

echo "==> Commit the version bump"
git add -- "${changed[@]}"
git commit -m "chore(release): v$version"

echo "==> Tag and push"
git tag -a "v$version" -m "v$version"
git push origin master
git push origin "v$version"

printf '\nReleased v%s.\nrelease-docker.yml is building GHCR images; the GitHub Release is published\nonly after the release gate passes.\n  gh run watch\n  gh release view v%s\n' \
    "$version" "$version"
