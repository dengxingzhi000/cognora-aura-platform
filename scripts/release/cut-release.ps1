<#
.SYNOPSIS
Cut a release: bump every Maven module, commit, tag and push.

.DESCRIPTION
The only supported way to change the project version. Runs
versions-maven-plugin across the whole reactor (com.scm.parent aggregates
bom + platform + scm + ecom + lms), re-verifies the result with
scripts/ci/check_release_version.py, then commits, tags and pushes.

Pushing the tag is what starts .github/workflows/release-docker.yml, whose
release gate refuses to build unless the tag is on master, CI is green for
that commit, and every pom.xml declares the tag version. This script does
not bypass that gate.

.PARAMETER Version
Semantic version without the leading v, e.g. 2.6.0 or 2.6.0-rc.1.

.PARAMETER SkipCiCheck
Skip only the local `gh` pre-check (emergency use). The CI-side gate still
applies, so the tag will fail the release instead of silently shipping.

.EXAMPLE
.\scripts\release\cut-release.ps1 -Version 2.6.0
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true, Position = 0)]
    [string]$Version,

    [switch]$SkipCiCheck
)

$ErrorActionPreference = "Stop"

function Fail([string]$Message) {
    Write-Host "ERROR: $Message" -ForegroundColor Red
    exit 1
}

function Invoke-Step([string]$Description, [scriptblock]$Action) {
    Write-Host "==> $Description" -ForegroundColor Cyan
    & $Action
    if ($LASTEXITCODE -ne 0) {
        Fail "$Description failed (exit $LASTEXITCODE)."
    }
}

if ($Version -notmatch '^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)(-[0-9A-Za-z.-]+)?$') {
    Fail "Version must be semver without the v prefix, e.g. 2.6.0 or 2.6.0-rc.1 (got '$Version')."
}

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
Set-Location $repoRoot

$mvn = if (Get-Command mvn -ErrorAction SilentlyContinue) {
    "mvn"
} elseif (Test-Path (Join-Path $repoRoot "mvnw.bat")) {
    Join-Path $repoRoot "mvnw.bat"
} else {
    Fail "Neither mvn nor mvnw.bat is available."
}

$branch = (& git rev-parse --abbrev-ref HEAD).Trim()
if ($LASTEXITCODE -ne 0 -or $branch -ne "master") {
    Fail "Releases are cut from master (current branch: $branch)."
}

$dirty = @(& git status --porcelain --untracked-files=no)
if ($dirty.Count -gt 0) {
    Fail "Working tree has uncommitted tracked changes:`n$($dirty -join "`n")"
}

Invoke-Step "Fetch origin/master and tags" { & git fetch origin master --tags --prune }

& git rev-parse -q --verify "refs/tags/v$Version" *> $null
if ($LASTEXITCODE -eq 0) {
    Fail "Tag v$Version already exists; tags are immutable, pick the next version."
}

$ahead = (& git rev-list --count "origin/master..HEAD").Trim()
$behind = (& git rev-list --count "HEAD..origin/master").Trim()
if ($ahead -ne "0" -or $behind -ne "0") {
    Fail "Local master is not identical to origin/master (ahead=$ahead, behind=$behind)."
}

if ($Version -notmatch "-") {
    $latestTag = (& git tag --list "v*" --sort=-v:refname | Select-Object -First 1)
    if ($latestTag) {
        $latestTag = $latestTag.Trim()
        if ($latestTag -match '^v(\d+\.\d+\.\d+)$') {
            $latestVersion = [version]$Matches[1]
            if ([version]$Version -le $latestVersion) {
                Fail "Version $Version must be greater than the latest tag $latestTag."
            }
        }
    }
}

if (-not $SkipCiCheck) {
    if (-not (Get-Command gh -ErrorAction SilentlyContinue)) {
        Fail "GitHub CLI (gh) is required for the CI pre-check; install it or pass -SkipCiCheck."
    }
    $repo = (& gh repo view --json nameWithOwner --jq .nameWithOwner).Trim()
    $sha = (& git rev-parse HEAD).Trim()
    $run = (& gh api "repos/$repo/actions/workflows/maven-build.yml/runs?head_sha=$sha&per_page=1" --jq '.workflow_runs[0] // empty | "\(.status) \(.conclusion)"')
    if ($LASTEXITCODE -ne 0 -or -not $run) {
        Fail "No CI run found for $sha. Push to master and wait for 'SCM Platform CI/CD' first."
    }
    $parts = $run.Trim() -split '\s+'
    if ($parts[0] -ne "completed" -or ($parts[1] -ne "success" -and $parts[1] -ne "skipped")) {
        Fail "CI for $sha is '$($run.Trim())'; a release tag must point at a green master commit."
    }
    Write-Host "CI pre-check: $($run.Trim())" -ForegroundColor Green
}

Invoke-Step "Bump all modules to $Version" {
    & $mvn -B -q versions:set "-DnewVersion=$Version" -DprocessAllModules=true -DgenerateBackupPoms=false -f com.scm.parent/pom.xml
}

$changed = @(& git diff --name-only)
if ($changed.Count -eq 0) {
    Fail "versions:set changed nothing (project is already at $Version?)."
}
$unexpected = @($changed | Where-Object { $_ -notmatch '(^|/)pom\.xml$' })
if ($unexpected.Count -gt 0) {
    Fail "versions:set touched non-pom files:`n$($unexpected -join "`n")"
}

$python = if (Get-Command python -ErrorAction SilentlyContinue) { "python" } else { "python3" }
Invoke-Step "Verify pom version consistency" {
    & $python scripts/ci/check_release_version.py --expected $Version
}

Invoke-Step "Commit the version bump" {
    & git add -- $changed
    & git commit -m "chore(release): v$Version"
}

Invoke-Step "Create annotated tag v$Version" {
    & git tag -a "v$Version" -m "v$Version"
}

Invoke-Step "Push master" { & git push origin master }
Invoke-Step "Push tag v$Version" { & git push origin "v$Version" }

Write-Host ""
Write-Host "Released v$Version." -ForegroundColor Green
Write-Host "release-docker.yml is building GHCR images; the GitHub Release is published"
Write-Host "only after the release gate passes."
Write-Host "  gh run watch"
Write-Host "  gh release view v$Version"
