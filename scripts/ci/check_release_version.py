#!/usr/bin/env python3
"""Fail when Maven module versions drift, or do not match a release tag.

Every module in this reactor pins its own <version> instead of inheriting
${project.version}, so a partial `versions:set` or a hand edit can leave the
build on two versions at once. That mismatch stays invisible until an image
tagged `v2.6.0` ships jars whose manifests say `2.2.0`.

Usage:
    python3 scripts/ci/check_release_version.py
        All poms must agree on one version (runs in the branch CI).

    python3 scripts/ci/check_release_version.py --expected 2.6.0
        ... and that version must equal the release tag (runs in the tag gate).

Exit codes: 0 = consistent, 1 = drift, 2 = unreadable pom.
"""

from __future__ import annotations

import argparse
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

NS = {"m": "http://maven.apache.org/POM/4.0.0"}

# Nested checkouts and generated output are not part of this reactor.
SKIP_DIRS = {
    "target",
    "node_modules",
    ".git",
    "cognora-aura-web",
    "enterprise-agent",
    "browser-agent-spike",
    ".vmcheck",
    ".vmdeploy",
    ".m2repo",
    ".trae",
    ".idea",
}


def project_version(pom: Path) -> str | None:
    """The version Maven resolves for this module: own <version>, else parent's."""
    root = ET.parse(pom).getroot()
    node = root.find("m:version", NS)
    if node is None:
        node = root.find("m:parent/m:version", NS)
    if node is None:
        return None
    text = (node.text or "").strip()
    return text or None


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--repo-root",
        default=Path(__file__).resolve().parents[2],
        type=Path,
        help="repository root (defaults to two levels above this script)",
    )
    parser.add_argument(
        "--expected",
        default=None,
        help="version every pom must declare, e.g. the tag name without the leading v",
    )
    args = parser.parse_args()

    root = args.repo_root.resolve()
    versions: dict[str, list[str]] = {}

    for pom in sorted(root.rglob("pom.xml")):
        if any(part in SKIP_DIRS for part in pom.parts):
            continue
        try:
            version = project_version(pom)
        except ET.ParseError as exc:
            print(f"FAIL: cannot parse {pom.relative_to(root)}: {exc}")
            return 2
        if version is None:
            print(f"FAIL: {pom.relative_to(root)} declares neither <version> nor a parent version")
            return 2
        if version.startswith("${"):
            print(
                f"FAIL: {pom.relative_to(root)} uses the unresolved property {version}; "
                "release gate needs a literal version"
            )
            return 2
        versions.setdefault(version, []).append(str(pom.relative_to(root)))

    if not versions:
        print("FAIL: no pom.xml found")
        return 2

    distinct = sorted(versions)
    if len(distinct) > 1:
        print(f"FAIL: {len(distinct)} different project versions across the reactor:")
        for version in distinct:
            print(f"  {version}:")
            for pom in versions[version]:
                print(f"    - {pom}")
        print(
            "Fix: bump every module with `scripts/release/cut-release.ps1 -Version <x.y.z>` "
            "(or `mvn versions:set -DnewVersion=<x.y.z> -DprocessAllModules=true "
            "-DgenerateBackupPoms=false -f com.scm.parent/pom.xml`)."
        )
        return 1

    actual = distinct[0]
    count = sum(len(paths) for paths in versions.values())
    if args.expected is not None and actual != args.expected:
        print(
            f"FAIL: tag expects version {args.expected}, but all {count} pom.xml files "
            f"declare {actual}. A tag must identify the artifacts it builds."
        )
        return 1

    expected_note = f" (matches tag {args.expected})" if args.expected else ""
    print(f"OK: {count} pom.xml files declare version {actual}{expected_note}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
