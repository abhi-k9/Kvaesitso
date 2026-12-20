#!/usr/bin/env python3
"""Write one CSV row per tracked path, including removals since an optional base revision.

The file checks are mechanical. Read the diff and run the Android and docs tests separately.
Only object IDs and paths appear in the output, never the text of a suspected credential.
"""
import argparse
import csv
import io
import json
from pathlib import PurePosixPath
import re
import subprocess
import sys
import xml.etree.ElementTree as xml
import zipfile

PRIVATE = re.compile(
    rb"-----BEGIN (?:[A-Z0-9]+ )?PRIVATE KEY-----|"
    rb"(?:gh[pousr]_|github_pat_|xox[baprs]-|AIza|sk_live_|AKIA)[A-Za-z0-9_-]{16,}|"
    rb"https?://[^/?\s:]+:[^/\s@]+@"
)


def tree(revision):
    entries = subprocess.check_output(
        ["git", "ls-tree", "--full-tree", "-rz", "--end-of-options", revision]
    )
    result = {}
    for entry in entries.split(b"\0"):
        if entry:
            meta, path = entry.split(b"\t", 1)
            result[path.decode()] = meta.split()[-1].decode()
    return result


def check(path, content):
    ext = PurePosixPath(path).suffix.lower()
    if ext == ".jar":
        with zipfile.ZipFile(io.BytesIO(content)) as archive:
            if archive.testzip() is not None:
                raise ValueError("corrupt JAR")
        return "JAR integrity"
    if ext in {".png", ".webp", ".jpg", ".slob", ".woff", ".woff2", ".ttf"}:
        return "binary inventory"
    if PRIVATE.search(content):
        raise ValueError("possible private credential")
    text = content.decode("utf-8-sig")
    if ext in {".xml", ".svg"}:
        xml.fromstring(text)
        return "XML and credential scan"
    if ext == ".json":
        json.loads(text)
        return "JSON and credential scan"
    return "UTF-8 and credential scan"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", help="also inventory files removed since this revision")
    parser.add_argument("--revision", default="HEAD")
    args = parser.parse_args()
    before = tree(args.base) if args.base else {}
    after = tree(args.revision)
    rows = csv.writer(sys.stdout)
    rows.writerow(["path", "change", "git_object", "check", "result"])
    failed = False
    # A single Git process avoids starting one command per file on a large Android checkout.
    with subprocess.Popen(["git", "cat-file", "--batch"], stdin=subprocess.PIPE, stdout=subprocess.PIPE) as git:
        for path in sorted(before.keys() | after.keys()):
            oid = after.get(path) or before[path]
            change = "tracked"
            if args.base:
                if path not in after:
                    change = "removed"
                elif path not in before:
                    change = "added"
                else:
                    change = "unchanged" if before[path] == oid else "modified"
            git.stdin.write((oid + "\n").encode())
            git.stdin.flush()
            header = git.stdout.readline().split()
            if len(header) != 3 or header[1] != b"blob":
                raise RuntimeError(f"Expected a Git blob for {path}")
            content = git.stdout.read(int(header[2]))
            if git.stdout.read(1) != b"\n":
                raise RuntimeError(f"Incomplete Git object for {path}")
            try:
                result = check(path, content)
            except (ValueError, xml.ParseError, zipfile.BadZipFile) as error:
                rows.writerow([path, change, oid, type(error).__name__, "review"])
                failed = True
            else:
                rows.writerow([path, change, oid, result, "checked"])
    return int(failed or git.returncode != 0)


if __name__ == "__main__":
    sys.exit(main())
