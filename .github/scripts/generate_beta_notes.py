#!/usr/bin/env python3
"""Generate GitHub pre-release notes for a NotallyX Beta release.

Resolution priority for the changelog body (below the standard BETA header):
1. Manual notes file provided via --notes-file (when non-empty).
2. Matching unreleased section in CHANGELOG.md (only if v<version> is not already a git tag).
3. Auto-generated changelog from GitHub merged PRs (if GITHUB_TOKEN is available) and
   git commits since the latest stable v* tag.
"""

from __future__ import annotations

import argparse
import json
import os
import pathlib
import re
import subprocess
import sys
import urllib.error
import urllib.request

REPO_ROOT = pathlib.Path(__file__).resolve().parents[2]
MAX_ITEMS_PER_SECTION = 50
ISSUE_REF_RE = re.compile(r"(?<![/\w\[])#(\d+)\b")
FEAT_RE = re.compile(r"^feat(?:\([^)]+\))?!?:\s*(.+)$", re.IGNORECASE)
FIX_RE = re.compile(r"^fix(?:\([^)]+\))?!?:\s*(.+)$", re.IGNORECASE)
NOISE_RE = re.compile(
    r"^(?:spec|chore|ci|docs?|style|test|refactor|build)(?:\([^)]+\))?!?:\s*",
    re.IGNORECASE,
)


def run_git(args: list[str], cwd: pathlib.Path = REPO_ROOT) -> str | None:
    try:
        return subprocess.check_output(
            ["git", *args],
            cwd=cwd,
            text=True,
            stderr=subprocess.DEVNULL,
        ).strip()
    except Exception:
        return None


def resolve_latest_stable_tag(target_sha: str) -> str | None:
    """Return the nearest reachable v* tag, falling back to the highest v* tag in the repo."""
    described = run_git(["describe", "--tags", "--abbrev=0", "--match", "v*", target_sha])
    if described:
        return described
    all_tags = run_git(["tag", "--list", "v*", "--sort=-version:refname"])
    if all_tags:
        return all_tags.splitlines()[0].strip() or None
    return None


def tag_exists(tag_name: str) -> bool:
    out = run_git(["tag", "--list", tag_name])
    return bool(out and tag_name in out.splitlines())


def extract_unreleased_changelog_section(
    changelog_path: pathlib.Path, version: str
) -> str | None:
    """Return body of matching CHANGELOG.md section if v<version> is not yet tagged."""
    if not changelog_path.is_file():
        return None
    if tag_exists(f"v{version}"):
        return None

    lines = changelog_path.read_text(encoding="utf-8").splitlines()
    heading_re = re.compile(r"^## \[v?([^\]]+)\]")

    in_section = False
    section_lines: list[str] = []
    for line in lines:
        match = heading_re.match(line)
        if match:
            if in_section:
                break
            if match.group(1).strip() == version:
                in_section = True
        elif in_section:
            if line.strip().startswith("[Full Changelog]"):
                continue
            section_lines.append(line)

    body = "\n".join(section_lines).strip()
    return body or None


def fetch_github_generated_prs(
    repo: str, version: str, target_sha: str, previous_tag: str | None
) -> list[str]:
    """Query GitHub's generate-notes API for merged PR bullets. Fails soft when offline."""
    token = os.environ.get("GITHUB_TOKEN") or os.environ.get("GH_TOKEN")
    if not token or "/" not in repo:
        return []

    payload: dict[str, str] = {
        "tag_name": f"v{version}-BETA",
        "target_commitish": target_sha,
    }
    if previous_tag:
        payload["previous_tag_name"] = previous_tag

    req = urllib.request.Request(
        url=f"https://api.github.com/repos/{repo}/releases/generate-notes",
        data=json.dumps(payload).encode("utf-8"),
        headers={
            "Authorization": f"Bearer {token}",
            "Accept": "application/vnd.github+json",
            "Content-Type": "application/json",
            "X-GitHub-Api-Version": "2022-11-28",
        },
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=15) as resp:
            data = json.loads(resp.read().decode("utf-8"))
    except (urllib.error.URLError, TimeoutError, json.JSONDecodeError, OSError) as exc:
        print(f"WARN: GitHub generate-notes API unavailable ({exc}); using git log.", file=sys.stderr)
        return []

    body = str(data.get("body") or "")
    pr_bullets = [
        line.strip()
        for line in body.splitlines()
        if line.strip().startswith("* ")
    ]
    return pr_bullets


def link_issue_refs(text: str, repo: str) -> str:
    return ISSUE_REF_RE.sub(
        lambda m: f"[#{m.group(1)}](https://github.com/{repo}/issues/{m.group(1)})",
        text,
    )


def format_commit_bullet(subject: str, short_sha: str, full_sha: str, repo: str) -> str:
    linked = link_issue_refs(subject.strip(), repo)
    return f"- {linked} ([`{short_sha}`](https://github.com/{repo}/commit/{full_sha}))"


def cap_items(items: list[str], limit: int = MAX_ITEMS_PER_SECTION) -> list[str]:
    if len(items) <= limit:
        return items
    remaining = len(items) - limit
    return [
        *items[:limit],
        f"- _...and {remaining} more commits (see Full Changelog)_",
    ]


def build_git_log_changelog(
    repo: str, version: str, target_sha: str, previous_tag: str | None
) -> str:
    rev_range = f"{previous_tag}..{target_sha}" if previous_tag else target_sha
    log_args = ["log", "--no-merges", "--pretty=format:%H%x1f%h%x1f%s", rev_range]
    if not previous_tag:
        log_args.extend(["-n", str(MAX_ITEMS_PER_SECTION)])

    raw_log = run_git(log_args) or ""
    features: list[str] = []
    fixes: list[str] = []
    others: list[str] = []
    minor_others: list[str] = []

    for line in raw_log.splitlines():
        parts = line.split("\x1f", 2)
        if len(parts) != 3:
            continue
        full_sha, short_sha, subject = parts
        subject = subject.strip()
        if not subject:
            continue

        feat_match = FEAT_RE.match(subject)
        if feat_match:
            features.append(format_commit_bullet(feat_match.group(1), short_sha, full_sha, repo))
            continue

        fix_match = FIX_RE.match(subject)
        if fix_match:
            fixes.append(format_commit_bullet(fix_match.group(1), short_sha, full_sha, repo))
            continue

        bullet = format_commit_bullet(subject, short_sha, full_sha, repo)
        if NOISE_RE.match(subject):
            minor_others.append(bullet)
        else:
            others.append(bullet)

    pr_bullets = fetch_github_generated_prs(repo, version, target_sha, previous_tag)

    sections: list[str] = []
    if features:
        sections.append("### Added Features\n\n" + "\n".join(cap_items(features)))
    if fixes:
        sections.append("### Fixed Bugs\n\n" + "\n".join(cap_items(fixes)))
    if others:
        sections.append("### Other Changes\n\n" + "\n".join(cap_items(others)))
    elif not features and not fixes and minor_others:
        sections.append("### Changes\n\n" + "\n".join(cap_items(minor_others)))
    if pr_bullets:
        sections.append("### Merged Pull Requests\n\n" + "\n".join(cap_items(pr_bullets)))

    if not sections:
        if previous_tag:
            return f"_No new commits since `{previous_tag}`._"
        return "_Preview build._"

    return "\n\n".join(sections)


def main() -> int:
    parser = argparse.ArgumentParser(description="Generate NotallyX beta release notes.")
    parser.add_argument("--version", required=True, help="Numeric version (e.g. 8.0.0).")
    parser.add_argument("--output", required=True, type=pathlib.Path, help="Output markdown path.")
    parser.add_argument(
        "--repo",
        default=os.environ.get("GITHUB_REPOSITORY", "Crustack/NotallyX"),
        help="GitHub repository in owner/name format.",
    )
    parser.add_argument(
        "--target-sha",
        default=None,
        help="Commit SHA being released (defaults to HEAD).",
    )
    parser.add_argument(
        "--notes-file",
        type=pathlib.Path,
        default=None,
        help="Optional file with custom release notes override.",
    )
    parser.add_argument(
        "--previous-tag",
        default=None,
        help="Optional base v* tag override for changelog diffing.",
    )
    args = parser.parse_args()

    version = args.version.strip().lstrip("vV")
    version = re.sub(r"-beta$", "", version, flags=re.IGNORECASE)

    target_sha = args.target_sha or run_git(["rev-parse", "HEAD"]) or "HEAD"
    short_sha = run_git(["rev-parse", "--short", target_sha]) or target_sha[:8]
    previous_tag = args.previous_tag or resolve_latest_stable_tag(target_sha)

    header_lines = [
        "## BETA RELEASE",
        "",
        f"See [README.md#beta-releases](https://github.com/{args.repo}?tab=readme-ov-file#beta-releases) for further details.",
        "",
        "> [!NOTE]",
        f"> Preview build **`v{version}-BETA`** (commit [`{short_sha}`](https://github.com/{args.repo}/commit/{target_sha})). "
        "Installs side-by-side as **NotallyX BETA** on Android (`com.philkes.notallyx.beta`) and Desktop "
        "(separate `NotallyX-BETA` data directory) without touching your regular NotallyX notes.",
    ]
    if previous_tag:
        header_lines.extend(
            [
                "",
                f"[Full Changelog](https://github.com/{args.repo}/compare/{previous_tag}...beta)",
            ]
        )

    source_label = "auto-generated"
    body: str | None = None

    if args.notes_file and args.notes_file.is_file():
        manual = args.notes_file.read_text(encoding="utf-8").strip()
        if manual:
            body = manual
            source_label = "manual input"

    if body is None:
        changelog_body = extract_unreleased_changelog_section(REPO_ROOT / "CHANGELOG.md", version)
        if changelog_body:
            body = changelog_body
            source_label = f"CHANGELOG.md (unreleased v{version})"

    if body is None:
        body = build_git_log_changelog(args.repo, version, target_sha, previous_tag)
        source_label = f"git/GitHub commits since {previous_tag or 'start'}"

    final_markdown = "\n".join(header_lines).strip() + "\n\n" + body.strip() + "\n"
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(final_markdown, encoding="utf-8")
    print(f"Generated beta release notes ({source_label}) -> {args.output}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
