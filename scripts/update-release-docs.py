#!/usr/bin/env python3
"""Update release canon from the ship pipeline. Deterministic, no network."""
import argparse
import datetime
import pathlib
import re
import sys

p = argparse.ArgumentParser()
for name in ["version", "code", "apk", "bytes", "sha", "tests", "phone", "desktop", "branch", "commits", "date"]:
    p.add_argument("--" + name, required=True)
args = p.parse_args()

root = pathlib.Path(__file__).resolve().parent.parent
commits = [line.strip() for line in pathlib.Path(args.commits).read_text().splitlines() if line.strip()]
features = "\n".join("- " + c for c in commits) or "- Release handoff."

# STATUS.md: prepend the new release section.
status = root / "STATUS.md"
text = status.read_text()
section = f"""## Release — {args.version} ({args.date})

| | |
|---|---|
| Version | **{args.version}** |
| versionCode | **{args.code}** |
| APK | `{args.apk}` · R8 · **{args.bytes} bytes** |
| SHA-256 | `{args.sha}` |
| Tests | **{args.tests} tests, 0 failures** |
| Phone | **{args.phone}** |
| Desktop | **{args.desktop}** |
| Handoff | `{args.branch}` |

### Changed

{features}

"""
if f"## Release — {args.version} " not in text:
    marker = text.find("## Release — ")
    if marker < 0:
        sys.exit("STATUS.md has no Release section")
    text = text[:marker] + section + text[marker:]
    status.write_text(text)

# Current handoff blocks.
for name in ["AGENTS.md", "HANDOFF.md"]:
    path = root / name
    text = path.read_text()
    text = re.sub(r"(?m)^Version       .*$", f"Version       {args.version}", text)
    text = re.sub(r"(?m)^Code          .*$", f"Code          {args.code}", text)
    text = re.sub(r"(?m)^Tests         .*$", f"Tests         {args.tests} green", text)
    text = re.sub(r"(?m)^R8 APK        .*$", f"R8 APK        {args.apk} ({args.bytes} bytes, signed, published on /dl)", text)
    text = re.sub(r"(?m)^Phone         .*$", f"Phone         {args.phone}", text)
    text = re.sub(r"(?m)^Desktop       .*$", f"Desktop       {args.desktop}", text)
    text = re.sub(r"dist/baki-compose-[0-9.]+\.apk", args.apk, text)
    text = re.sub(r"Current release: \*\*[0-9.]+ / code [0-9]+\*\*\.", f"Current release: **{args.version} / code {args.code}**.", text)
    text = re.sub(r"(?m)^Current release: .*$", f"Current release: **{args.version} / code {args.code}**.", text)
    text = re.sub(r"(?m)^Phone: .*$", f"Phone: **{args.phone}**", text)
    text = re.sub(r"(?m)^Desktop: .*$", f"Desktop: **{args.desktop}**", text)
    text = re.sub(r"(?m)^- Phone: .*$", f"- Phone: **{args.phone}**", text)
    text = re.sub(r"(?m)^- Desktop: .*$", f"- Desktop: **{args.desktop}**", text)
    text = re.sub(r"aligned at the [0-9.]+", f"aligned at the {args.version}", text)
    text = re.sub(r"No known release-blocking issue in [0-9.]+\.", f"No known release-blocking issue in {args.version}.", text)
    text = re.sub(r"Tests: \*\*[0-9]+ green\*\*", f"Tests: **{args.tests} green**", text)
    path.write_text(text)

# Design canon.
path = root / "DESIGN_LAW.md"
if path.exists():
    text = path.read_text()
    text = re.sub(r"\*\*Canon version:\*\* .*? · \*\*Updated:\*\* .*", f"**Canon version:** {args.version} · **Updated:** {args.date}", text)
    path.write_text(text)
