#!/usr/bin/env python3
"""Validate Android metadata and require a bump for every app/build input change."""
from __future__ import annotations

import argparse
import re
import subprocess
import sys
from pathlib import Path


VERSION_RE = re.compile(r"^\d+\.\d+\.\d+$")


def parse_release_metadata(text: str) -> tuple[str, int]:
    name_match = re.search(r"""\bversionName\s*(?:=)?\s*["']([^"']+)["']""", text)
    code_match = re.search(r"""\bversionCode\s*(?:=)?\s*(\d+)""", text)
    if not name_match or not code_match:
        raise ValueError("Could not read versionName/versionCode from Gradle metadata")
    version_name = name_match.group(1).strip()
    version_code = int(code_match.group(1))
    if not VERSION_RE.fullmatch(version_name):
        raise ValueError("versionName must use MAJOR.MINOR.PATCH format")
    if version_code < 1:
        raise ValueError("versionCode must be a positive integer")
    return version_name, version_code


def version_tuple(value: str) -> tuple[int, int, int]:
    if not VERSION_RE.fullmatch(value):
        raise ValueError("Version must use MAJOR.MINOR.PATCH format")
    return tuple(int(part) for part in value.split("."))


def validate_version_bump(current: tuple[str, int], previous: tuple[str, int]) -> None:
    current_name, current_code = current
    previous_name, previous_code = previous
    if current_code <= previous_code:
        raise ValueError(
            f"versionCode must increase: current={current_code}, previous={previous_code}"
        )
    if version_tuple(current_name) <= version_tuple(previous_name):
        raise ValueError(
            f"versionName must increase: current={current_name}, previous={previous_name}"
        )


def is_release_input(path: str) -> bool:
    """Return whether a changed path can affect the produced Android APK."""
    normalized = path.replace("\\", "/")
    if normalized.startswith(("app/", "gradle/")):
        return True
    if normalized in {"gradle.properties", "gradlew", "gradlew.bat"}:
        return True
    return "/" not in normalized and (
        normalized.endswith(".gradle") or normalized.endswith(".gradle.kts")
    )


def read_changed_paths(base_ref: str | None) -> set[str]:
    refs: list[str] = []
    if base_ref and not re.fullmatch(r"0+", base_ref):
        refs.append(base_ref)
    refs.append("HEAD^")

    for ref in dict.fromkeys(refs):
        result = subprocess.run(
            ["git", "diff", "--name-only", "--no-renames", ref, "HEAD"],
            check=False,
            capture_output=True,
            text=True,
        )
        if result.returncode == 0:
            return {line.strip() for line in result.stdout.splitlines() if line.strip()}

    if base_ref and not re.fullmatch(r"0+", base_ref):
        raise ValueError(f"Could not compare changed files against base commit {base_ref}")
    return set()


def validate_release_input_changes(
    current: tuple[str, int],
    previous: tuple[str, int] | None,
    changed_paths: set[str],
) -> list[str]:
    release_changes = sorted(path for path in changed_paths if is_release_input(path))
    if not release_changes:
        return []

    if previous is None:
        raise ValueError(
            "App/build inputs changed, but the previous release metadata could not be read; "
            "refusing to build an unverified release."
        )
    if current == previous:
        examples = ", ".join(release_changes[:5])
        raise ValueError(
            "App/build inputs changed without a version bump. Increase both versionName "
            f"and versionCode in app/build.gradle.kts. Changed paths: {examples}"
        )

    validate_version_bump(current, previous)
    return release_changes


def read_previous_metadata(gradle_path: Path, base_ref: str | None) -> tuple[str, int] | None:
    refs: list[str] = []
    if base_ref and not re.fullmatch(r"0+", base_ref):
        refs.append(base_ref)
    refs.append("HEAD^")
    for ref in dict.fromkeys(refs):
        result = subprocess.run(
            ["git", "show", f"{ref}:{gradle_path.as_posix()}"],
            check=False,
            capture_output=True,
            text=True,
        )
        if result.returncode == 0:
            try:
                return parse_release_metadata(result.stdout)
            except ValueError:
                continue
    return None


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--gradle-file", required=True)
    parser.add_argument("--readme", default="README.md", help=argparse.SUPPRESS)
    parser.add_argument("--apk-prefix", help="Validate the canonical release APK prefix")
    parser.add_argument("--base-ref", help="Base commit used to validate version monotonicity")
    args = parser.parse_args()

    gradle_path = Path(args.gradle_file)
    if not gradle_path.is_file():
        print(f"::error::Missing Gradle metadata file: {gradle_path}")
        return 1

    try:
        current = parse_release_metadata(gradle_path.read_text(encoding="utf-8"))
        if args.apk_prefix and not re.fullmatch(r"[a-z0-9]+(?:-[a-z0-9]+)*", args.apk_prefix):
            raise ValueError("--apk-prefix must be a lowercase hyphenated slug")

        changed_paths = read_changed_paths(args.base_ref)
        previous = read_previous_metadata(gradle_path, args.base_ref)
        release_changes = validate_release_input_changes(current, previous, changed_paths)

        if release_changes:
            validate_version_bump(current, previous)
            print(
                f"Release bump verified for {len(release_changes)} app/build input file(s): "
                f"{previous[0]} ({previous[1]}) -> {current[0]} ({current[1]})."
            )
        else:
            print(
                f"No app/build input changes detected; version bump not required. "
                f"Current version: {current[0]} (versionCode {current[1]})."
            )

        print(f"Gradle application metadata verified: {current[0]} (versionCode {current[1]}).")
        return 0
    except (OSError, ValueError) as error:
        print(f"::error::{error}")
        return 1


if __name__ == "__main__":
    sys.exit(main())
