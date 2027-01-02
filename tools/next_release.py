#!/usr/bin/env python3
"""Prepares the next release from the commit messages since the last version tag.

"fix:" raises the patch version, "feat:" the minor one and "feat!:" (or a BREAKING CHANGE footer) the
major one. Other types make no release. Writes the version, versionCode + 1, the date and the changelog
section into the files, the release notes into the file given as argument, and prints the version.
Prints nothing and changes nothing when there is nothing to release.
"""
import datetime
import pathlib
import re
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
HEADER = re.compile(r"^(?P<type>[a-z]+)(\([^)]*\))?(?P<breaking>!)?: +(?P<text>.+)$")
SECTIONS = {"feat": "Added", "fix": "Fixed"}


def git(*args):
    return subprocess.run(["git", *args], cwd=ROOT, check=True, capture_output=True, text=True).stdout.strip()


def plan(version, messages):
    """The next version and its notes for [messages], oldest first; None when there is nothing to release."""
    notes, bump = {}, 0
    for message in messages:
        header = HEADER.match(message.split("\n", 1)[0])
        if not header:
            continue
        breaking = bool(header["breaking"]) or re.search(r"^BREAKING[ -]CHANGE: ", message, re.M) is not None
        if header["type"] not in SECTIONS and not breaking:
            continue
        bump = max(bump, 3 if breaking else 2 if header["type"] == "feat" else 1)
        text = header["text"][0].upper() + header["text"][1:].rstrip(".") + "."
        notes.setdefault(SECTIONS.get(header["type"], "Changed"), []).append(("**Breaking:** " if breaking else "") + text)
    if not bump:
        return None
    major, minor, patch = map(int, version.split("."))
    new = {1: (major, minor, patch + 1), 2: (major, minor + 1, 0), 3: (major + 1, 0, 0)}[bump]
    body = "\n\n".join(f"### {s}\n\n" + "\n".join(f"- {t}" for t in notes[s]) for s in ("Added", "Changed", "Fixed") if s in notes)
    return ".".join(map(str, new)), body


def replace(path, pattern, new):
    file = ROOT / path
    text, count = re.subn(pattern, new, file.read_text(encoding="utf-8"), count=1, flags=re.M)
    if count != 1:
        sys.exit(f"{path}: no match for {pattern}")
    file.write_text(text, encoding="utf-8")


def main():
    tag = git("describe", "--tags", "--abbrev=0", "--match", "v[0-9]*")
    messages = [m.strip() for m in git("log", "--reverse", "--no-merges", "--format=%B%x00", f"{tag}..HEAD").split("\0")]
    release = plan(tag[1:], messages)
    if not release:
        return
    version, body = release
    today = datetime.date.today().isoformat()
    replace("app/build.gradle.kts", r"(versionCode = )(\d+)", lambda m: f"{m[1]}{int(m[2]) + 1}")
    replace("app/build.gradle.kts", r'(versionName = ")[^"]+', lambda m: m[1] + version)
    replace("CITATION.cff", r"^(version: ).+$", lambda m: m[1] + version)
    replace("CITATION.cff", r"^(date-released: ).+$", lambda m: m[1] + today)
    replace("CHANGELOG.md", r"^## \[", lambda m: f"## [{version}] — {today}\n\n{body}\n\n## [")
    pathlib.Path(sys.argv[1]).write_text(body + "\n", encoding="utf-8")
    print(version)


if __name__ == "__main__":
    main()
