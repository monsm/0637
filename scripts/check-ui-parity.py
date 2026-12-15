#!/usr/bin/env python3
"""Adaptive + platform-difference contract (D6).

Two files make a platform difference or a layout band legal:
contracts/adaptive.json (three width bands, one IA) and
contracts/platform-differences.json (a fact + a reason per entry). This gate
checks the files are honest and that every width breakpoint the two UI trees
actually branch on is a number adaptive.json already documents — a new
breakpoint must be written down here first. The shells must still branch at
the documented boundary.

Usage: check-ui-parity.py [repo-root]
       check-ui-parity.py --self-test
"""
import json
import re
import sys
from pathlib import Path

ROOT = "."
ADAPTIVE = "contracts/adaptive.json"
DIFFS = "contracts/platform-differences.json"
IOS_SHELL = "ios/DuckApp/ContentView.swift"
KT_SHELL = "android/app/src/main/java/ai/duck/microduck/Shell.kt"
IOS_TREE = "ios/DuckApp"
ANDROID_TREE = "android/app/src/main/java/ai/duck/microduck"
# Guards against an empty width or height, not layout bands.
SIZE_GUARDS = {0, 1}
# A width compared against a number: that number is the breakpoint.
WIDTH_COMPARISON = re.compile(
    r"((?:[A-Za-z_][A-Za-z0-9_.]*)?[Ww]idth)\s*(<=|>=|<|>)\s*(\d+)")


def strip_comments(text):
    """The text without its comments, so a commented-out breakpoint cannot
    pass for a live one and a doc comment cannot trip the gate.

    String literals are kept intact: a URL like "http://127.0.0.1:8765/state"
    must not be mistaken for the start of a line comment."""
    out = []
    i = 0
    n = len(text)
    while i < n:
        c = text[i]
        if c == '"':
            j = i + 1
            while j < n:
                if text[j] == "\\":
                    j += 2
                    continue
                if text[j] == '"':
                    j += 1
                    break
                j += 1
            out.append(text[i:j])
            i = j
            continue
        if c == "/" and i + 1 < n and text[i + 1] == "/":
            j = text.find("\n", i)
            i = n if j < 0 else j
            continue
        if c == "/" and i + 1 < n and text[i + 1] == "*":
            j = text.find("*/", i + 2)
            i = n if j < 0 else j + 2
            continue
        out.append(c)
        i += 1
    return "".join(out)


def tree_files(root, directory, suffix):
    """Every source file of the tree, relative to the repo root."""
    base = root / directory
    if not base.is_dir():
        return []
    out = []
    for path in sorted(base.rglob(f"*{suffix}")):
        out.append(str(path.relative_to(root)).replace("\\", "/"))
    return out


def breakpoints(text):
    """Every (name, operator, value) the text compares a width against."""
    found = []
    for match in WIDTH_COMPARISON.finditer(text):
        value = int(match.group(3))
        if value in SIZE_GUARDS:
            continue
        found.append((match.group(1), match.group(2), value))
    return found


def documented_widths(adaptive):
    """The numbers adaptive.json's bands name: the only widths the code may
    branch on."""
    allowed = set()
    for band in adaptive.get("bands", []):
        for number in re.findall(r"\d+", str(band.get("width", ""))):
            allowed.add(int(number))
    return allowed


def self_test():
    """The scan must read the whole number, not its prefix: `width < 6000` is
    a breakpoint nobody documented, and a size guard is not a breakpoint."""
    cases = [
        ("let p = maxWidth < 600.dp", [(600, "<")]),
        ("if geometry.size.width < 600 {", [(600, "<")]),
        ("guard size.width > 0 else {", []),
        ("guard size.width >= 1 else {", []),
        ("if width < 6000 {", [(6000, "<")]),
        ("if width <= 500 {", [(500, "<=")]),
        ("// width < 7000", []),
        ("/* width < 8000 */", []),
        ('let u = URL(string: "http://127.0.0.1:8765/state")', []),
    ]
    for source, expected in cases:
        found = sorted((value, op) for _, op, value in breakpoints(strip_comments(source)))
        if found != sorted(expected):
            print(f"::error::ui-parity self-test failed on {source!r}: "
                  f"{found} != {sorted(expected)}")
            return 1
    adaptive = {"bands": [{"id": "compact", "width": "< 600"},
                          {"id": "medium", "width": "600 - 899"},
                          {"id": "regular", "width": ">= 900"}]}
    if documented_widths(adaptive) != {600, 899, 900}:
        print("::error::ui-parity self-test failed: the documented widths are "
              "not read out of the bands")
        return 1
    print("ui-parity self-test ok")
    return 0


def main(argv):
    if "--self-test" in argv:
        return self_test()
    root = Path(argv[1]) if len(argv) > 1 else Path(ROOT)
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    failures = []
    adaptive = json.loads((root / ADAPTIVE).read_text(encoding="utf-8"))
    bands = adaptive.get("bands", [])
    ids = [b.get("id") for b in bands]
    if ids != ["compact", "medium", "regular"]:
        failures.append(f"adaptive bands must be compact/medium/regular, got {ids}")
    if not any("< 600" in b.get("width", "") for b in bands):
        failures.append("adaptive.json must document the 600 boundary")

    allowed = documented_widths(adaptive)
    if not allowed:
        failures.append("adaptive.json names no width boundary at all")

    diffs = json.loads((root / DIFFS).read_text(encoding="utf-8")).get("differences", [])
    seen = set()
    for entry in diffs:
        for field in ("id", "feature", "ios", "android", "reason"):
            if not entry.get(field):
                failures.append(f"platform difference {entry.get('id', '?')} is missing {field}")
        if entry.get("id") in seen:
            failures.append(f"duplicate platform difference id: {entry.get('id')}")
        seen.add(entry.get("id"))
        if entry.get("ios", "") == entry.get("android", ""):
            failures.append(f"{entry.get('id')}: two ends listed identically — not a difference")

    # Every width breakpoint the two UI trees branch on must be a number
    # adaptive.json documents. The shells are part of the walk.
    for directory, suffix in ((IOS_TREE, ".swift"), (ANDROID_TREE, ".kt")):
        for rel in tree_files(root, directory, suffix):
            path = root / rel
            text = strip_comments(path.read_text(encoding="utf-8", errors="replace"))
            for name, op, value in breakpoints(text):
                if value not in allowed:
                    failures.append(
                        f"{rel}: {name} {op} {value} is a width breakpoint "
                        f"adaptive.json does not document — write it down "
                        f"first (documented: {sorted(allowed)})")

    # The one-thumb shell still branches at the documented boundary.
    for rel in (IOS_SHELL, KT_SHELL):
        path = root / rel
        if not path.exists():
            failures.append(f"{rel} is missing")
            continue
        text = strip_comments(path.read_text(encoding="utf-8", errors="replace"))
        if not any(op == "<" and value == 600 for _, op, value in breakpoints(text)):
            failures.append(f"{rel} no longer branches at width < 600 "
                            "(adaptive.json owns that number)")

    if failures:
        print("::error::adaptive/platform contract not met")
        for failure in failures:
            print("  " + failure)
        return 1
    print(f"adaptive/platform contract holds: {len(bands)} bands, {len(diffs)} platform facts")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
