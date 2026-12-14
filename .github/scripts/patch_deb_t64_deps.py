#!/usr/bin/env python3
"""Rewrite Ubuntu 24.04+ `t64` package dependencies inside a `.deb` to OR-alternatives.

`jpackage --type deb` on Ubuntu 24.04+ (`ubuntu-latest`) resolves shared libraries via
`dpkg-shlibdeps` to 64-bit `time_t` transition package names (e.g. `libasound2t64`,
`libpng16-16t64`), which do not exist on Ubuntu 22.04 / Linux Mint 21 / Debian 12.

Rewriting `<pkg>t64 [constraint]` to `<pkg>t64 [constraint] | <pkg>` keeps the `.deb`
installable on both newer (`t64`) and older (non-`t64`) Debian/Ubuntu/Mint releases.
"""

from __future__ import annotations

import argparse
import pathlib
import re
import subprocess
import sys
import tempfile

T64_CLAUSE_RE = re.compile(
    r"^(?P<base>[a-z0-9][a-z0-9+.-]*?)t64(?P<arch>:[a-z0-9-]+)?(?P<ver>\s*\([^)]*\))?$"
)


def rewrite_depends_value(depends_value: str) -> tuple[str, list[tuple[str, str]]]:
    """Return (updated_depends_value, list_of_(before, after)_rewrites)."""
    rewritten_clauses: list[str] = []
    changes: list[tuple[str, str]] = []

    for raw_clause in depends_value.split(","):
        clause = raw_clause.strip()
        if not clause:
            continue
        if "|" in clause:
            rewritten_clauses.append(clause)
            continue

        match = T64_CLAUSE_RE.match(clause)
        if match:
            base = match.group("base")
            arch = match.group("arch") or ""
            updated = f"{clause} | {base}{arch}"
            rewritten_clauses.append(updated)
            changes.append((clause, updated))
        else:
            rewritten_clauses.append(clause)

    return ", ".join(rewritten_clauses), changes


def patch_control_text(control_text: str) -> tuple[str, list[tuple[str, str]]]:
    lines = control_text.splitlines()
    out_lines: list[str] = []
    changes: list[tuple[str, str]] = []

    i = 0
    while i < len(lines):
        line = lines[i]
        if line.startswith("Depends:"):
            # Collect any RFC822 folded continuation lines
            value_parts = [line[len("Depends:") :].strip()]
            i += 1
            while i < len(lines) and (lines[i].startswith(" ") or lines[i].startswith("\t")):
                value_parts.append(lines[i].strip())
                i += 1
            full_value = " ".join(p for p in value_parts if p)
            updated_value, field_changes = rewrite_depends_value(full_value)
            changes.extend(field_changes)
            out_lines.append(f"Depends: {updated_value}")
        else:
            out_lines.append(line)
            i += 1

    return "\n".join(out_lines) + "\n", changes


def patch_deb(deb_path: pathlib.Path) -> int:
    if not deb_path.is_file():
        print(f"ERROR: .deb file not found: {deb_path}", file=sys.stderr)
        return 1

    with tempfile.TemporaryDirectory(prefix="patch-deb-t64-") as tmp:
        work_dir = pathlib.Path(tmp) / "pkg"
        subprocess.check_call(["dpkg-deb", "-R", str(deb_path), str(work_dir)])

        control_path = work_dir / "DEBIAN" / "control"
        if not control_path.is_file():
            print(f"ERROR: Missing DEBIAN/control inside {deb_path}", file=sys.stderr)
            return 1

        original = control_path.read_text(encoding="utf-8")
        updated, changes = patch_control_text(original)

        if not changes:
            print(f"No standalone t64 dependencies found in {deb_path.name}; left unchanged.")
            return 0

        control_path.write_text(updated, encoding="utf-8")
        repacked = pathlib.Path(tmp) / deb_path.name
        subprocess.check_call(
            ["dpkg-deb", "--root-owner-group", "-b", str(work_dir), str(repacked)]
        )
        repacked.replace(deb_path)

        print(f"Patched {len(changes)} t64 dependency clause(s) in {deb_path.name}:")
        for before, after in changes:
            print(f"  {before}  ->  {after}")

        final_depends = subprocess.check_output(
            ["dpkg-deb", "-f", str(deb_path), "Depends"], text=True
        ).strip()
        print(f"Final Depends: {final_depends}")

    return 0


def main() -> int:
    parser = argparse.ArgumentParser(
        description="Patch Ubuntu 24.04+ t64 dependencies in a .deb into OR-alternatives."
    )
    parser.add_argument("deb", type=pathlib.Path, help="Path to the .deb file to patch in place.")
    args = parser.parse_args()
    return patch_deb(args.deb)


if __name__ == "__main__":
    raise SystemExit(main())
