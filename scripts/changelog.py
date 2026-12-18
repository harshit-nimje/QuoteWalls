#!/usr/bin/env python3
"""Turn git history into release notes, and keep CHANGELOG.md in order.

Usage (CI calls this):
    python3 scripts/changelog.py --version 1.2 --build 7 \
        --out release-notes.md --changelog CHANGELOG.md

Notes are grouped by conventional-commit prefix. Anything unrecognised lands in
"Other". No dependencies, no network, safe to run twice.
"""
from __future__ import annotations

import argparse
import re
import subprocess
import sys
from datetime import datetime, timezone

GROUPS = [
    ("feat", "New"),
    ("fix", "Fixed"),
    ("perf", "Faster"),
    ("refactor", "Changed"),
    ("style", "Changed"),
    ("docs", "Docs"),
    ("build", "Build"),
    ("ci", "Build"),
    ("test", "Build"),
    ("chore", "Chore"),
]
SKIP = ("[skip ci]",)
CONVENTIONAL = re.compile(r"^(?P<type>[a-z]+)(?:\((?P<scope>[^)]+)\))?!?:\s*(?P<subject>.+)$")


def git(*args: str) -> str:
    return subprocess.run(["git", *args], capture_output=True, text=True, check=False).stdout.strip()


def last_tag() -> str | None:
    tag = git("describe", "--tags", "--abbrev=0")
    return tag or None


def commits(since: str | None) -> list[tuple[str, str]]:
    rng = f"{since}..HEAD" if since else "-25"
    raw = git("log", rng, "--no-merges", "--pretty=format:%h\x1f%s")
    out = []
    for line in raw.splitlines():
        if "\x1f" not in line:
            continue
        sha, subject = line.split("\x1f", 1)
        if any(s in subject for s in SKIP) or subject.startswith("docs: changelog"):
            continue
        out.append((sha.strip(), subject.strip()))
    return out


def classify(subject: str) -> tuple[str, str]:
    m = CONVENTIONAL.match(subject)
    if not m:
        return "Other", subject
    kind = m.group("type").lower()
    for key, label in GROUPS:
        if kind == key:
            text = m.group("subject").strip()
            if m.group("scope"):
                text = f"**{m.group('scope')}** — {text}"
            return label, text
    return "Other", m.group("subject").strip()


def notes(version: str, build: str, items: list[tuple[str, str]]) -> tuple[str, str]:
    day = datetime.now(timezone.utc).strftime("%d %b %Y")
    buckets: dict[str, list[str]] = {}
    for sha, subject in items:
        label, text = classify(subject)
        buckets.setdefault(label, []).append(f"- {text} ({sha})")

    order = [label for _, label in GROUPS] + ["Other"]
    seen, ordered = set(), []
    for label in order:
        if label in buckets and label not in seen:
            seen.add(label)
            ordered.append(label)

    lines = [
        f"**QuoteWalls v{version}** · build {build} · {day}",
        "",
        "Signed APK. Install with `adb install -r` or a file manager (allow install from unknown "
        "sources). Every build shares one permanent key, so a new release installs over the old one "
        "and keeps your data; uninstall once if you are coming from a debug-signed build.",
        "",
    ]
    if not ordered:
        lines += ["Maintenance build — no user-facing changes.", ""]
    for label in ordered:
        lines += [f"### {label}", *buckets[label], ""]
    grouped = "\n".join(lines[4:]).strip()  # drop the release-notes preamble
    lines += [
        "---",
        "Full history: [CHANGELOG.md](../blob/main/CHANGELOG.md) · "
        f"compare: [all commits](https://github.com/harshit-nimje/QuoteWalls/commits/main)",
    ]
    return "\n".join(lines) + "\n", grouped


def update_changelog(path: str, version: str, build: str, body: str) -> None:
    day = datetime.now(timezone.utc).strftime("%Y-%m-%d")
    header = "# Changelog\n\nEvery release, newest first. Generated from commits by `scripts/changelog.py`.\n"
    try:
        with open(path, encoding="utf-8") as f:
            existing = f.read()
    except FileNotFoundError:
        existing = header
    marker = f"## v{version} — build {build}"
    if marker in existing:
        return
    if existing.startswith("# Changelog"):
        existing = existing.split("\n", 3)[-1] if existing.count("\n") > 2 else ""
    else:
        existing = "\n" + existing
    entry = f"\n## v{version} — build {build} — {day}\n\n" + body.strip() + "\n"
    with open(path, "w", encoding="utf-8") as f:
        f.write(header + entry + "\n" + existing.strip() + "\n")


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--version", required=True)
    ap.add_argument("--build", required=True)
    ap.add_argument("--out", default="release-notes.md")
    ap.add_argument("--changelog", default="CHANGELOG.md")
    args = ap.parse_args()

    items = commits(last_tag())
    if not items:
        print("no commits since last tag; writing a maintenance note", file=sys.stderr)
    body, grouped = notes(args.version, args.build, items)

    with open(args.out, "w", encoding="utf-8") as f:
        f.write(body)
    update_changelog(args.changelog, args.version, args.build, grouped)
    print(f"wrote {args.out} and {args.changelog} ({len(items)} commits)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
