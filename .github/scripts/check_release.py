#!/usr/bin/env python3
"""Validate NotallyX release readiness and optionally extract release notes.

Checks:
1. gradle.properties app.versionName / app.versionCode / app.lastVersionName consistency
2. CHANGELOG.md contains a non-empty section for the version (and matches newest section)
3. fastlane/metadata/android/<locale>/changelogs/<versionCode>.txt exists, is non-empty,
   and stays within Google Play's 500-character limit for every configured locale.
"""

from __future__ import annotations

import argparse
import pathlib
import re
import subprocess
import sys

PLAY_CHANGELOG_MAX_CHARS = 500
REPO_ROOT = pathlib.Path(__file__).resolve().parents[2]


def read_gradle_properties(path: pathlib.Path) -> dict[str, str]:
    props: dict[str, str] = {}
    for raw_line in path.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        props[key.strip()] = value.strip()
    return props


def parse_semver(version: str) -> tuple[int, int, int] | None:
    match = re.fullmatch(r"(\d+)\.(\d+)\.(\d+)", version)
    if not match:
        return None
    return tuple(int(part) for part in match.groups())  # type: ignore[return-value]


def expected_version_code_base(semver: tuple[int, int, int]) -> int:
    major, minor, patch = semver
    return major * 10000 + minor * 100 + patch * 10


def get_latest_git_tag(repo_root: pathlib.Path) -> str | None:
    try:
        out = subprocess.check_output(
            ["git", "tag", "--list", "v*", "--sort=-version:refname"],
            cwd=repo_root,
            text=True,
            stderr=subprocess.DEVNULL,
        ).strip()
        return out.splitlines()[0] if out else None
    except Exception:
        return None


def get_previous_tag_version_code(repo_root: pathlib.Path, tag: str) -> int | None:
    try:
        content = subprocess.check_output(
            ["git", "show", f"{tag}:gradle.properties"],
            cwd=repo_root,
            text=True,
            stderr=subprocess.DEVNULL,
        )
        for line in content.splitlines():
            if line.strip().startswith("app.versionCode="):
                return int(line.split("=", 1)[1].strip())
    except Exception:
        return None
    return None


def extract_changelog_section(
    changelog_path: pathlib.Path, version: str
) -> tuple[str | None, str | None]:
    """Return (newest_heading_version, matched_section_markdown)."""
    lines = changelog_path.read_text(encoding="utf-8").splitlines()
    heading_re = re.compile(r"^## \[v?([^\]]+)\]")

    newest_version: str | None = None
    in_section = False
    section_lines: list[str] = []

    for line in lines:
        match = heading_re.match(line)
        if match:
            found_ver = match.group(1).strip()
            if newest_version is None:
                newest_version = found_ver
            if in_section:
                break
            if found_ver == version:
                in_section = True
                section_lines.append(line)
        elif in_section:
            section_lines.append(line)

    if not section_lines:
        return newest_version, None

    markdown = "\n".join(section_lines).strip() + "\n"
    return newest_version, markdown


def discover_fastlane_locales(repo_root: pathlib.Path) -> list[str]:
    locales: set[str] = set()
    fastlane_dir = repo_root / "fastlane" / "metadata" / "android"
    if fastlane_dir.is_dir():
        for entry in fastlane_dir.iterdir():
            if entry.is_dir() and not entry.name.startswith("."):
                locales.add(entry.name)

    app_gradle = repo_root / "app" / "build.gradle.kts"
    if app_gradle.is_file():
        text = app_gradle.read_text(encoding="utf-8")
        block = re.search(
            r"translateFastlane\s*\{[^}]*targetLanguages\s*=\s*setOf\(([^)]*)\)",
            text,
            re.DOTALL,
        )
        if block:
            for loc in re.findall(r'"([^"]+)"', block.group(1)):
                locales.add(loc)

    return sorted(locales)


def main() -> int:
    parser = argparse.ArgumentParser(description="Validate NotallyX release readiness.")
    parser.add_argument(
        "--expected-version",
        help="Target version name without leading 'v' (defaults to app.versionName in gradle.properties).",
    )
    parser.add_argument(
        "--extract-notes",
        type=pathlib.Path,
        help="Write the extracted CHANGELOG.md section for the target version to this path.",
    )
    parser.add_argument(
        "--allow-same-as-tag",
        action="store_true",
        help="Do not fail when app.versionName/versionCode equals the latest git tag (useful for CI on tagged commits).",
    )
    args = parser.parse_args()

    errors: list[str] = []
    warnings: list[str] = []

    gradle_props_path = REPO_ROOT / "gradle.properties"
    if not gradle_props_path.is_file():
        print(f"FAIL: Missing {gradle_props_path}", file=sys.stderr)
        return 1

    props = read_gradle_properties(gradle_props_path)
    version_name = props.get("app.versionName", "")
    version_code_str = props.get("app.versionCode", "")
    last_version_name = props.get("app.lastVersionName", "")

    print(
        f"gradle.properties: app.versionName={version_name!r}, "
        f"app.versionCode={version_code_str!r}, app.lastVersionName={last_version_name!r}"
    )

    if args.expected_version and version_name != args.expected_version:
        errors.append(
            f"app.versionName '{version_name}' does not match expected version '{args.expected_version}'."
        )

    semver = parse_semver(version_name)
    if semver is None:
        errors.append(
            f"app.versionName '{version_name}' must be numeric MAJOR.MINOR.PATCH (required by jpackage MSI/DMG)."
        )

    version_code: int | None = None
    try:
        version_code = int(version_code_str)
        if version_code <= 0:
            errors.append(f"app.versionCode '{version_code_str}' must be a positive integer.")
    except ValueError:
        errors.append(f"app.versionCode '{version_code_str}' is not a valid integer.")

    if semver is not None and version_code is not None:
        base_code = expected_version_code_base(semver)
        if not (base_code <= version_code < base_code + 10):
            warnings.append(
                f"app.versionCode {version_code} deviates from standard scheme "
                f"{base_code}..{base_code + 9} for version {version_name}."
            )

    latest_tag = get_latest_git_tag(REPO_ROOT)
    head_tags: set[str] = set()
    try:
        head_tags = set(
            subprocess.check_output(
                ["git", "tag", "--points-at", "HEAD"],
                cwd=REPO_ROOT,
                text=True,
                stderr=subprocess.DEVNULL,
            ).splitlines()
        )
    except Exception:
        pass

    on_target_tag = f"v{version_name}" in head_tags
    if latest_tag and not (args.allow_same_as_tag or on_target_tag):
        latest_tag_ver = latest_tag.lstrip("v")
        latest_semver = parse_semver(latest_tag_ver)
        if semver is not None and latest_semver is not None and semver <= latest_semver:
            errors.append(
                f"app.versionName '{version_name}' must be strictly newer than latest git tag '{latest_tag}'."
            )
        prev_code = get_previous_tag_version_code(REPO_ROOT, latest_tag)
        if prev_code is not None and version_code is not None and version_code <= prev_code:
            errors.append(
                f"app.versionCode {version_code} must be strictly greater than {prev_code} from tag '{latest_tag}'."
            )

    # 2. CHANGELOG.md
    changelog_path = REPO_ROOT / "CHANGELOG.md"
    if not changelog_path.is_file():
        errors.append("CHANGELOG.md is missing.")
    else:
        newest_ver, section = extract_changelog_section(changelog_path, version_name)
        if section is None:
            errors.append(
                f"CHANGELOG.md has no section for version '{version_name}' "
                f"(expected heading '## [v{version_name}]...'; newest found is '{newest_ver}')."
            )
        else:
            if newest_ver != version_name:
                warnings.append(
                    f"CHANGELOG.md top section is '{newest_ver}', not '{version_name}'."
                )
            body_lines = [
                line.strip()
                for line in section.splitlines()[1:]
                if line.strip() and not line.strip().startswith("[Full Changelog]")
            ]
            if not body_lines:
                errors.append(
                    f"CHANGELOG.md section for '{version_name}' has no changelog entries."
                )
            if args.extract_notes is not None:
                args.extract_notes.parent.mkdir(parents=True, exist_ok=True)
                args.extract_notes.write_text(section, encoding="utf-8")
                print(f"Wrote release notes for {version_name} -> {args.extract_notes}")

    # 3. Fastlane changelogs for all configured locales
    locales = discover_fastlane_locales(REPO_ROOT)
    if not locales:
        errors.append("No Fastlane locales found under fastlane/metadata/android/.")
    elif version_code is not None:
        print(f"Checking Fastlane changelogs for versionCode={version_code} across locales: {locales}")
        for locale in locales:
            cl_file = (
                REPO_ROOT
                / "fastlane"
                / "metadata"
                / "android"
                / locale
                / "changelogs"
                / f"{version_code}.txt"
            )
            if not cl_file.is_file():
                errors.append(f"Missing Fastlane changelog: {cl_file.relative_to(REPO_ROOT)}")
                continue
            content = cl_file.read_text(encoding="utf-8").strip()
            if not content:
                errors.append(f"Empty Fastlane changelog: {cl_file.relative_to(REPO_ROOT)}")
            elif len(content) > PLAY_CHANGELOG_MAX_CHARS:
                errors.append(
                    f"Fastlane changelog {cl_file.relative_to(REPO_ROOT)} is {len(content)} chars "
                    f"(Google Play limit is {PLAY_CHANGELOG_MAX_CHARS})."
                )

    for w in warnings:
        print(f"WARN: {w}")
    for e in errors:
        print(f"FAIL: {e}", file=sys.stderr)

    if errors:
        print(f"\nRelease check FAILED with {len(errors)} error(s).", file=sys.stderr)
        return 1

    print("\nRelease check PASSED.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
