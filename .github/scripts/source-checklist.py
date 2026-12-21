#!/usr/bin/env python3
"""Write one CSV row per tracked path, including removals since an optional base revision.

The file checks are mechanical. Read the diff and run the Android and docs tests separately.
Only object IDs and paths appear in the output, never the text of a suspected credential.
"""
import argparse
import ast
from collections import defaultdict
import csv
import io
import json
from pathlib import PurePosixPath
import re
import subprocess
import sys
import tomllib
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


SIGNATURES = {
    ".png": b"\x89PNG\r\n\x1a\n", ".webp": b"RIFF", ".jpg": b"\xff\xd8\xff",
    ".slob": b"!-1SLOB\x1f", ".woff": b"wOFF", ".woff2": b"wOF2", ".ttf": b"\0\1\0\0",
}


def check(path, content):
    ext = PurePosixPath(path).suffix.lower()
    if ext == ".jar":
        with zipfile.ZipFile(io.BytesIO(content)) as archive:
            if archive.testzip() is not None:
                raise ValueError("corrupt JAR")
        return "JAR integrity"
    if ext in SIGNATURES:
        if not content.startswith(SIGNATURES[ext]) or (ext == ".webp" and content[8:12] != b"WEBP"):
            raise ValueError("unexpected binary header")
        return "binary header"
    if PRIVATE.search(content):
        raise ValueError("possible private credential")
    text = content.decode("utf-8-sig")
    if ext in {".xml", ".svg"}:
        xml.fromstring(text)
        return "XML and credential scan"
    if ext == ".json":
        json.loads(text)
        return "JSON and credential scan"
    if ext == ".toml":
        tomllib.loads(text)
        return "TOML and credential scan"
    if ext == ".py":
        ast.parse(text)
        return "Python syntax and credential scan"
    if ext == ".sh" or path == "gradlew":
        shell = "sh" if path == "gradlew" else "bash"
        if subprocess.run([shell, "-n"], input=content, stderr=subprocess.DEVNULL).returncode:
            raise ValueError("invalid shell script")
        return "shell syntax and credential scan"
    return "UTF-8 and credential scan"


def read_blob(git, oid):
    git.stdin.write((oid + "\n").encode())
    git.stdin.flush()
    header = git.stdout.readline().split()
    if len(header) != 3 or header[1] != b"blob":
        raise RuntimeError(f"Expected a Git blob for {oid}")
    content = git.stdout.read(int(header[2]))
    if git.stdout.read(1) != b"\n":
        raise RuntimeError(f"Incomplete Git object for {oid}")
    return content


def translation_keys(content):
    return {
        (item.tag, item.attrib["name"]) for item in xml.fromstring(content)
        if item.tag in {"string", "plurals", "string-array"} and item.get("translatable") != "false"
    }


def check_coverage(before, after):
    """Compare each existing locale with its own gaps, including regional variants."""
    failed = False
    for group, previous in sorted(before.items()):
        module, locale = group
        if locale == "values" or not previous:
            continue
        defaults = (module, "values")
        old_gaps = before[defaults] - previous
        new_gaps = after[defaults] - after[group]
        for kind, key in sorted(new_gaps - old_gaps):
            print(f"New translation gap in {module}/{locale} for {kind} {key}", file=sys.stderr)
            failed = True
    return not failed


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", help="also inventory files removed since this revision")
    parser.add_argument("--revision", default="HEAD")
    args = parser.parse_args()
    before = tree(args.base) if args.base else {}
    after = tree(args.revision)
    old_keys, new_keys = defaultdict(set), defaultdict(set)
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
            content = read_blob(git, oid)
            try:
                result = check(path, content)
                # English and gender variants intentionally inherit most of their resources.
                resource = re.fullmatch(
                    r"(core/i18n|plugins/sdk)/src/main/res/(values(?:-[a-z]{2,3}(?:-r[A-Z]{2})?)?)/[^/]+\.xml",
                    path,
                )
                if args.base and resource and not resource[2].startswith("values-en"):
                    group = resource.groups()
                    if path in before:
                        old = read_blob(git, before[path]) if change == "modified" else content
                        old_keys[group].update(translation_keys(old))
                    if path in after:
                        new_keys[group].update(translation_keys(content))
            except (ValueError, SyntaxError, xml.ParseError, zipfile.BadZipFile) as error:
                rows.writerow([path, change, oid, type(error).__name__, "review"])
                failed = True
            else:
                rows.writerow([path, change, oid, result, "checked"])
    return int(failed or git.returncode != 0 or not check_coverage(old_keys, new_keys))


if __name__ == "__main__":
    sys.exit(main())
