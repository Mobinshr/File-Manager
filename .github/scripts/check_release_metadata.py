#!/usr/bin/env python3
"""Validate Android release metadata and require monotonic release versions."""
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


def read_previous_metadata(gradle_path: Path, base_ref: str | None) -> tuple[str, int] | None:
    refs: list[str] = []
    if base_ref and not re.fullmatch(r"0+", base_ref):
        refs.append(base_ref)
    refs.append("HEAD^")
    for ref in refs:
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
        previous = read_previous_metadata(gradle_path, args.base_ref)
        if previous is not None:
            if current == previous:
                print(
                    f"Release metadata unchanged: {current[0]} "
                    f"(versionCode {current[1]}); no version bump is required."
                )
            else:
                validate_version_bump(current, previous)
                print(
                    f"Version bump verified: {previous[0]} ({previous[1]}) -> "
                    f"{current[0]} ({current[1]})."
                )
        else:
            print("No prior Gradle metadata commit was available; syntax and positive versionCode verified.")
        print(f"Gradle application metadata verified: {current[0]} (versionCode {current[1]}).")
        return 0
    except (OSError, ValueError) as error:
        print(f"::error::{error}")
        return 1


if __name__ == "__main__":
    sys.exit(main())
