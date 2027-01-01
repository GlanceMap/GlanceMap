#!/usr/bin/env python3
"""Fails when a phone view model that needs dependencies is created without its Factory.

The phone app's view models take their dependencies through a constructor and a companion
`Factory`. Compose's `viewModel()` without `factory =` still compiles, but the default factory
cannot build such a view model, so the app only crashes when that screen first opens. This check
finds those calls in the companion app's main and androidTest sources.

A view model needs a factory when its primary constructor takes parameters. Each `viewModel(...)`
call, under any import alias, must then pass `factory =`. The view model a call creates is read
from its type argument (`viewModel<X>()`) or from the declared type it is assigned to
(`val x: X = viewModel()`); a call whose view model cannot be told must pass a factory too.

Usage:
  scripts/check-viewmodel-factories.py
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCE_DIRS = (
    "glancemapcompanionapp/src/main",
    "glancemapcompanionapp/src/androidTest",
)

CLASS_HEADER = re.compile(r"\bclass\s+(\w+)\s*(?:(?:internal|private|public|protected)\s+constructor\s*)?\(")
EXTENDS_VIEW_MODEL = re.compile(r"\s*:\s*ViewModel\(\)")
ALIAS_IMPORT = re.compile(r"^import\s+androidx\.lifecycle\.viewmodel\.compose\.viewModel(?:\s+as\s+(\w+))?\s*$", re.M)


def kotlin_files(root: Path) -> list[Path]:
    return sorted(path for folder in SOURCE_DIRS for path in (root / folder).rglob("*.kt"))


def view_models_needing_factory(sources: dict[Path, str]) -> set[str]:
    """View models whose primary constructor takes parameters, so the default factory cannot build them."""
    needing = set()
    for text in sources.values():
        for match in CLASS_HEADER.finditer(text):
            params = arguments(text, match.end() - 1)
            if params is None or not params.strip():
                continue
            after = match.end() + len(params) + 1
            if EXTENDS_VIEW_MODEL.match(text, after):
                needing.add(match.group(1))
    return needing


def call_names(text: str) -> set[str]:
    """`viewModel` and every name this file imports Compose's `viewModel` as."""
    names = set()
    for match in ALIAS_IMPORT.finditer(text):
        names.add(match.group(1) or "viewModel")
    return names


def arguments(text: str, open_paren: int) -> str | None:
    """The text between the parenthesis at [open_paren] and its matching close, or None if unbalanced."""
    depth = 0
    for index in range(open_paren, len(text)):
        if text[index] == "(":
            depth += 1
        elif text[index] == ")":
            depth -= 1
            if depth == 0:
                return text[open_paren + 1 : index]
    return None


def missing_factories(sources: dict[Path, str], needing: set[str], root: Path) -> list[str]:
    problems = []
    for path, text in sources.items():
        for name in call_names(text):
            call = re.compile(
                r"(?:\b\w+\s*:\s*(?P<declared>\w+)\s*=\s*)?(?<![\w.])" + re.escape(name)
                + r"\s*(?:<\s*(?P<generic>\w+)\s*>)?\s*\("
            )
            for match in call.finditer(text):
                before = text[: match.start()].rstrip()
                if before.endswith("fun"):
                    continue
                args = arguments(text, match.end() - 1)
                if args is None or re.search(r"\bfactory\s*=", args):
                    continue
                created = match.group("generic") or match.group("declared")
                if created is not None and created not in needing:
                    continue
                line = text.count("\n", 0, match.start()) + 1
                what = created or "a view model of unknown type"
                problems.append(f"{path.relative_to(root)}:{line}: {name}() creates {what} without factory =")
    return sorted(problems)


def main(root: Path = ROOT) -> int:
    sources = {path: path.read_text(encoding="utf-8", errors="replace") for path in kotlin_files(root)}
    problems = missing_factories(sources, view_models_needing_factory(sources), root)
    if problems:
        print("View models that take dependencies must be created with their Factory:", file=sys.stderr)
        for problem in problems:
            print(f"  {problem}", file=sys.stderr)
        print("Pass factory = <ViewModel>.Factory (see docs/architecture/phone-app-structure.md).", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
