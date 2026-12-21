#!/usr/bin/env python3
"""Summarize Android lint and export the untranslated resources by locale."""

import argparse
from collections import Counter
import csv
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="fail on errors outside launcher translation gaps")
    args = parser.parse_args()
    reports = sorted(Path(".").glob("*/*/build/reports/lint-results-*elease.xml"))
    if not reports:
        sys.exit("No release lint reports found")
    counts = Counter()
    gaps = set()
    failed = False
    for report in reports:
        module = report.parents[2]
        for issue in ET.parse(report).iter("issue"):
            severity, kind = issue.get("severity"), issue.get("id")
            counts[severity, kind] += 1
            message = issue.get("message", "")
            if kind == "MissingTranslation":
                # Android lint reports one error per key, listing every affected locale.
                names = re.findall(r'"([^"]+)"', message)
                if len(names) < 2:
                    sys.exit(f"Unexpected translation diagnostic in {report}")
                gaps.update((str(module), locale, names[0]) for locale in names[1:])
                if module == Path("core/i18n"):
                    continue
            if severity in {"Fatal", "Error"}:
                failed = True
            location = issue.find("location")
            file = location.get("file", "").removeprefix(f"{Path.cwd()}/") if location is not None else ""
            line = location.get("line", "") if location is not None else ""
            print(f"{severity} {kind} {file}:{line} {message}")
    with open("translation-gaps.csv", "w", encoding="utf-8", newline="") as output:
        rows = csv.writer(output)
        rows.writerow(["module", "locale", "resource"])
        rows.writerows(sorted(gaps))
    print(f"{len(reports)} reports, {len(gaps)} missing locale/resource pairs")
    for (severity, kind), count in counts.most_common():
        print(f"{count:6} {severity:12} {kind}")
    return int(args.check and failed)


if __name__ == "__main__":
    sys.exit(main())
