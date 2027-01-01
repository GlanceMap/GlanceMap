#!/usr/bin/env python3
"""Ratchet check for Kotlin file size and complexity suppressions.

Production Kotlin files may not exceed the line limit. Files that already did when the
baseline was recorded are listed with their size and may shrink but never grow. Complexity
suppressions (function- and file-level) are counted per rule and may not increase; when
they decrease, the baseline must be lowered in the same change so the slack cannot be reused.

Usage:
  scripts/check-code-size.py            check against code-size-baseline.json
  scripts/check-code-size.py --update   lower the baseline to the current state (never raises it)
"""
from __future__ import annotations

import argparse
import json
import re
import subprocess
import sys
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
BASELINE = ROOT / "code-size-baseline.json"
TEST_DIRS = ("/test/", "/androidTest/", "/testFixtures/", "/benchmark/")
RULES = (
    "ComplexCondition",
    "CyclomaticComplexMethod",
    "LargeClass",
    "LongMethod",
    "LongParameterList",
    "NestedBlockDepth",
    "TooManyFunctions",
)
SUPPRESS = re.compile(r"@(file:)?Suppress\s*\(([^)]*)\)", re.DOTALL)
RULE_NAME = re.compile(r'"(?:detekt[.:])?([A-Za-z]+)"')


def production_kotlin_files(root: Path) -> list[str]:
    listed = subprocess.run(
        ["git", "ls-files", "--cached", "--others", "--exclude-standard", "--", "*.kt"],
        cwd=root,
        check=True,
        capture_output=True,
        text=True,
    ).stdout.splitlines()
    return sorted(
        path
        for path in set(listed)
        if not any(part in f"/{path}" for part in TEST_DIRS) and (root / path).is_file()
    )


def measure(root: Path) -> tuple[dict[str, int], Counter, Counter]:
    sizes: dict[str, int] = {}
    function_level: Counter = Counter()
    file_level: Counter = Counter()
    for path in production_kotlin_files(root):
        text = (root / path).read_text(encoding="utf-8", errors="replace")
        sizes[path] = text.count("\n") + (0 if text.endswith("\n") or not text else 1)
        for match in SUPPRESS.finditer(text):
            target = file_level if match.group(1) else function_level
            for rule in RULE_NAME.findall(match.group(2)):
                if rule in RULES:
                    target[rule] += 1
    return sizes, function_level, file_level


def load_baseline(path: Path) -> dict:
    return json.loads(path.read_text(encoding="utf-8"))


def write_baseline(path: Path, baseline: dict) -> None:
    path.write_text(json.dumps(baseline, indent=2, sort_keys=True) + "\n", encoding="utf-8")


def check(root: Path, baseline: dict) -> tuple[list[str], list[str]]:
    """Returns (failures, notes)."""
    limit = baseline["maxLines"]
    allowed = baseline["oversizedFiles"]
    sizes, function_level, file_level = measure(root)
    failures: list[str] = []
    notes: list[str] = []

    for path, lines in sizes.items():
        recorded = allowed.get(path)
        if recorded is None and lines > limit:
            failures.append(f"{path}: {lines} lines exceeds the {limit}-line limit")
        elif recorded is not None and lines > recorded:
            failures.append(f"{path}: grew to {lines} lines; it may not grow past its recorded {recorded}")
        elif recorded is not None and lines < recorded:
            notes.append(f"{path}: shrank from {recorded} to {lines} lines")
    for path in sorted(set(allowed) - set(sizes)):
        notes.append(f"{path}: listed in the baseline but no longer exists")

    for level, counts in (("function", function_level), ("file", file_level)):
        recorded_counts = baseline["suppressions"][level]
        for rule in RULES:
            current, recorded = counts[rule], recorded_counts.get(rule, 0)
            if current > recorded:
                failures.append(
                    f"{level}-level @Suppress(\"{rule}\"): {current} > baseline {recorded}; "
                    "split the code instead of suppressing the rule"
                )
            elif current < recorded:
                failures.append(
                    f"{level}-level @Suppress(\"{rule}\"): {current} < baseline {recorded}; "
                    "lower the baseline with scripts/check-code-size.py --update"
                )
    return failures, notes


def update(root: Path, baseline: dict) -> list[str]:
    """Lowers the baseline to the current state; returns the failures that block it."""
    limit = baseline["maxLines"]
    allowed = baseline["oversizedFiles"]
    sizes, function_level, file_level = measure(root)
    blocked = [
        f"{path}: {lines} lines"
        for path, lines in sizes.items()
        if lines > allowed.get(path, limit)
    ]
    for level, counts in (("function", function_level), ("file", file_level)):
        recorded_counts = baseline["suppressions"][level]
        blocked += [
            f"{level}-level @Suppress(\"{rule}\"): {counts[rule]} > {recorded_counts.get(rule, 0)}"
            for rule in RULES
            if counts[rule] > recorded_counts.get(rule, 0)
        ]
    if blocked:
        return blocked
    baseline["oversizedFiles"] = {path: lines for path, lines in sizes.items() if lines > limit}
    baseline["suppressions"] = {
        "function": {rule: function_level[rule] for rule in RULES},
        "file": {rule: file_level[rule] for rule in RULES},
    }
    return []


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--update", action="store_true", help="lower the baseline to the current state")
    parser.add_argument("--root", type=Path, default=ROOT, help=argparse.SUPPRESS)
    args = parser.parse_args(argv)
    baseline_path = args.root / BASELINE.name
    baseline = load_baseline(baseline_path)

    if args.update:
        blocked = update(args.root, baseline)
        if blocked:
            print("Baseline not updated; these exceed it and must be fixed first:", file=sys.stderr)
            print("\n".join(f"  {item}" for item in blocked), file=sys.stderr)
            return 1
        write_baseline(baseline_path, baseline)
        print(f"Updated {baseline_path.name}.")
        return 0

    failures, notes = check(args.root, baseline)
    for note in notes:
        print(f"note: {note} (run scripts/check-code-size.py --update to lock it in)")
    if failures:
        print("Code size check failed:", file=sys.stderr)
        print("\n".join(f"  {failure}" for failure in failures), file=sys.stderr)
        return 1
    print(f"Code size check passed ({len(baseline['oversizedFiles'])} grandfathered files over {baseline['maxLines']} lines).")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
