#!/usr/bin/env python3
"""Coverage gate per feature.

Each feature adds one file to the gates directory of its tier, so features never edit a shared
list. A gate file holds one pattern per line; '#' starts a comment; a leading '!' excludes.

  backend  : patterns match 'package.Class' of the JaCoCo CSV report (fnmatch, e.g. 'ua.nure.neurorobot.wallet.*')
  frontend : patterns match the file path relative to the frontend directory (e.g. 'src/hooks/useWallet.ts')

Every matched class or file must reach the threshold on lines and on branches.

usage: coverage_gate.py jacoco <jacoco.csv> <gates-dir> [threshold]
       coverage_gate.py vitest <coverage-summary.json> <gates-dir> [threshold]
"""
import csv
import fnmatch
import json
import os
import sys


def load_gates(gates_dir):
    include, exclude = [], []
    if os.path.isdir(gates_dir):
        for name in sorted(os.listdir(gates_dir)):
            if not name.endswith(".gate"):
                continue
            with open(os.path.join(gates_dir, name), encoding="utf-8") as fh:
                for raw in fh:
                    line = raw.split("#", 1)[0].strip()
                    if not line:
                        continue
                    (exclude if line.startswith("!") else include).append(line.lstrip("!"))
    return include, exclude


def gated(name, include, exclude):
    return any(fnmatch.fnmatchcase(name, p) for p in include) and not any(
        fnmatch.fnmatchcase(name, p) for p in exclude
    )


def pct(covered, missed):
    total = covered + missed
    return 100.0 if total == 0 else 100.0 * covered / total


def jacoco_rows(path):
    with open(path, newline="", encoding="utf-8") as fh:
        for row in csv.DictReader(fh):
            name = f"{row['PACKAGE']}.{row['CLASS']}"
            yield (
                name,
                pct(int(row["LINE_COVERED"]), int(row["LINE_MISSED"])),
                pct(int(row["BRANCH_COVERED"]), int(row["BRANCH_MISSED"])),
            )


def vitest_rows(path):
    with open(path, encoding="utf-8") as fh:
        data = json.load(fh)
    root = os.path.dirname(os.path.dirname(os.path.abspath(path)))  # <frontend>/coverage/.. -> <frontend>
    for file, summary in data.items():
        if file == "total":
            continue
        rel = os.path.relpath(file, root) if os.path.isabs(file) else file
        lines, branches = summary["lines"], summary["branches"]
        yield (
            rel.replace(os.sep, "/"),
            100.0 if lines["total"] == 0 else float(lines["pct"]),
            100.0 if branches["total"] == 0 else float(branches["pct"]),
        )


def main(argv):
    if len(argv) < 4 or argv[1] not in ("jacoco", "vitest"):
        print(__doc__)
        return 2
    kind, report, gates_dir = argv[1], argv[2], argv[3]
    threshold = float(argv[4]) if len(argv) > 4 else 90.0
    include, exclude = load_gates(gates_dir)
    if not include:
        print(f"coverage gate: no gate files in {gates_dir}, nothing to check")
        return 0
    if not os.path.isfile(report):
        print(f"coverage gate: report {report} not found")
        return 1
    rows = list(jacoco_rows(report) if kind == "jacoco" else vitest_rows(report))
    checked = [r for r in rows if gated(r[0], include, exclude)]
    seen = {r[0] for r in checked}
    unmatched = [p for p in include if not any(fnmatch.fnmatchcase(n, p) for n in seen)]
    failed = [r for r in checked if r[1] < threshold or r[2] < threshold]
    print(f"coverage gate ({kind}): {len(checked)} gated, threshold {threshold:.0f} % lines and branches")
    for name, line, branch in sorted(failed):
        print(f"  BELOW  {name}  lines {line:.1f} %  branches {branch:.1f} %")
    for pattern in unmatched:
        print(f"  NO MATCH for gate pattern '{pattern}' (nothing in the report matches it)")
    if failed or unmatched:
        return 1
    print("  all gated classes and files are on target")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
