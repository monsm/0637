#!/usr/bin/env python3
"""Hold both shells to the one route table (B7, meeting section 5).

After B7 there is exactly one vocabulary for "which sheet is up": the route
enum on each end, with the skill ring living in a separate overlay field.
This gate pins the shape the meeting approved:

  - the case sets match the registered lists (no route can sneak in or
    silently disappear);
  - no loose `show*` navigation boolean survives on either end (the
    fourteen Android sheet booleans, the five iOS adapter bools and the
    drawer / instrument enums are gone, not renamed);
  - Android keeps BackHandler and gains rememberSaveable;
  - every route carries the `route-` tag prefix;
  - the pure reducer has JVM tests on Android and unit tests on iOS.

Pure stdlib. Usage: check-routes.py [repo-root]
"""
import re
import sys
from pathlib import Path

IOS_ROUTE = "ios/DuckApp/DuckRoute.swift"
ANDROID_ROUTE = "android/app/src/main/java/ai/duck/microduck/DuckRoute.kt"
ANDROID_SHELL = "android/app/src/main/java/ai/duck/microduck/Shell.kt"
JVM_TEST = "android/app/src/test/java/ai/duck/microduck/DuckRouteTest.kt"
IOS_TEST = "ios/DuckTests/DuckRouteTests.swift"
# The two app trees: a sheet tree can hide in any view file, not only in the
# five the first version of this gate happened to name.
IOS_TREE = "ios/DuckApp"
ANDROID_TREE = "android/app/src/main/java/ai/duck/microduck"

# Registered case sets. iOS carries the destinations that only exist there
# (photo preview, backup and A/B sheets); Android reaches backup/AB as
# instrument toggles, not sheets, so its table is a subset by design.
REGISTERED_IOS = {
    "instrument", "photo", "rules", "peers", "ai", "dance", "progress",
    "more", "diary", "postcards", "dex", "modes", "big", "backup", "ab",
    "playMore", "duckPanel", "tools",
}
REGISTERED_ANDROID = {
    "instrument", "rules", "peers", "ai", "dance", "progress", "more",
    "diary", "postcards", "dex", "modes", "big", "play-more", "duck-panel",
    "tools",
}

FAILURES = []


def fail(msg):
    FAILURES.append(msg)


def read(root, rel):
    p = root / rel
    if not p.exists():
        fail(f"{rel} missing")
        return ""
    return p.read_text(encoding="utf-8", errors="replace")


def strip_comments(text):
    """The text without its comments, so a commented-out declaration cannot
    pass for a live one and a doc comment cannot trip the gate.

    String literals are kept intact: a URL like "http://127.0.0.1:8765/state"
    must not be mistaken for the start of a line comment."""
    out = []
    i = 0
    n = len(text)
    while i < n:
        c = text[i]
        if c == '"':
            # Copy the string literal, honouring escapes.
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


def swift_cases(text):
    body = text.split("enum DuckRoute")[1].split("enum ShellOverlay")[0]
    return set(re.findall(r"^\s*case\s+([a-z][A-Za-z0-9_]*)\s*$", body, re.MULTILINE))


def kotlin_cases(text):
    body = text.split("enum class DuckRoute")[1].split(";")[0]
    return set(re.findall(r'^\s{4}[A-Z][A-Za-z0-9_]*\("([a-z0-9-]+)"\)', body, re.MULTILINE))


def main(argv):
    positional = [a for a in argv[1:] if not a.startswith("--")]
    root = Path(positional[0]) if positional else Path(".")
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    if "--self-test" in argv:
        return self_test(root)

    ios_text = read(root, IOS_ROUTE)
    kt_text = read(root, ANDROID_ROUTE)
    if ios_text:
        cases = swift_cases(ios_text)
        if cases != REGISTERED_IOS:
            fail(f"iOS route cases differ from the registered set: "
                 f"added={sorted(cases - REGISTERED_IOS)} "
                 f"missing={sorted(REGISTERED_IOS - cases)}")
        if '"route-' not in ios_text:
            fail("iOS routes lost the route- tag prefix")
    if kt_text:
        cases = kotlin_cases(kt_text)
        if cases != REGISTERED_ANDROID:
            fail(f"Android route cases differ from the registered set: "
                 f"added={sorted(cases - REGISTERED_ANDROID)} "
                 f"missing={sorted(REGISTERED_ANDROID - cases)}")
        if '"route-' not in kt_text:
            fail("Android routes lost the route- tag prefix")

    # Loose navigation booleans. Copy.showLess/showMore are strings, and
    # `showsChevron` is a row parameter — neither is navigation state.
    # showHint is a caption fade and showDetails a disclosure, not a route.
    # The scan covers every file of both app trees: a sheet tree can hide in
    # any view, not only in the five the first version named. Only a real
    # state declaration counts — @State / @Published on iOS, `by remember` on
    # Android — so a plain local or a Copy string is not a finding.
    allowed = {"showHint", "showDetails"}
    swift_state = re.compile(
        r"@(?:State|Published)\s+(?:private\s+)?var\s+"
        r"(show[A-Z][A-Za-z0-9_]*|destination|modal)\b")
    kotlin_state = re.compile(
        r"\bvar\s+(show[A-Z][A-Za-z0-9_]*|destination|modal)\s+by\s+remember\b")
    for directory, suffix, pattern in ((IOS_TREE, ".swift", swift_state),
                                       (ANDROID_TREE, ".kt", kotlin_state)):
        for rel in tree_files(root, directory, suffix):
            text = strip_comments(read(root, rel))
            bad = [name for name in pattern.findall(text) if name not in allowed]
            if bad:
                fail(f"{rel} still declares loose navigation state: {sorted(set(bad))}")

    shell = read(root, ANDROID_SHELL)
    if not shell:
        # A missing file must not pass: the checks below would simply not run.
        fail(f"{ANDROID_SHELL} is missing")
    else:
        # A commented-out BackHandler is not a BackHandler: the wiring is
        # proven from the code, not from a line that says so.
        shell_code = strip_comments(shell)
        if "BackHandler(" not in shell_code:
            fail("Shell.kt lost BackHandler")
        if "rememberSaveable(" not in shell_code:
            fail("Shell.kt does not save the route across process death")
        if "ShellOverlayReducer.reduce" not in shell_code:
            fail("Shell.kt does not go through the pure reducer")

    jvm = read(root, JVM_TEST)
    if not jvm:
        fail(f"{JVM_TEST} is missing")
    elif len(re.findall(r"@Test", strip_comments(jvm))) < 6:
        fail(f"{JVM_TEST} carries fewer than 6 reducer tests")
    ios_test = read(root, IOS_TEST)
    if not ios_test:
        fail(f"{IOS_TEST} is missing")
    elif len(re.findall(r"func test", strip_comments(ios_test))) < 4:
        fail(f"{IOS_TEST} carries fewer than 4 reducer tests")

    if FAILURES:
        for m in FAILURES:
            print(f"ROUTES {m}")
        print(f"::error::{len(FAILURES)} route-contract violations "
              "(one route table, no loose boolean trees)")
        return 1
    print("route contract holds: registered case sets, no loose show* state, "
          "BackHandler + saveable, route- tags, reducer tests present")
    return 0


def self_test(root):
    """The whole-tree scans, against a knowingly broken copy of the app tree.

    The three ways a sheet tree used to survive this gate: a declaration in a
    file the old five-file scan never named, a wiring call commented out, a
    doc comment quoting a state declaration. The registered route tables are
    read from the live repo, everything else from the scratch copy."""
    import shutil
    import tempfile
    scratch = Path(tempfile.mkdtemp(prefix="routes-selftest-"))
    try:
        for rel in (IOS_TREE, ANDROID_TREE):
            (scratch / rel).mkdir(parents=True, exist_ok=True)
        for rel in (IOS_ROUTE, ANDROID_ROUTE, ANDROID_SHELL, JVM_TEST, IOS_TEST):
            source = root / rel
            if source.exists():
                dest = scratch / rel
                dest.parent.mkdir(parents=True, exist_ok=True)
                shutil.copy(source, dest)
        global FAILURES
        # 1. A live tree copies clean.
        FAILURES = []
        run_checks(scratch)
        if FAILURES:
            print("::error::routes self-test failed: the live tree does not "
                  f"copy clean: {FAILURES[:3]}")
            return 1
        # 2. A loose boolean in a NEW file is found.
        (scratch / f"{IOS_TREE}/NewSheet.swift").write_text(
            "import SwiftUI\nstruct NewSheet: View {\n"
            "    @State private var showSheet = false\n}\n", encoding="utf-8")
        (scratch / f"{ANDROID_TREE}/NewPanel.kt").write_text(
            "import androidx.compose.runtime.*\n"
            "var showPanel by remember { mutableStateOf(false) }\n", encoding="utf-8")
        FAILURES = []
        run_checks(scratch)
        planted = {m.split()[0].rstrip(":").split("/")[-1]
                   for m in FAILURES if "still declares" in m}
        if planted != {"NewSheet.swift", "NewPanel.kt"}:
            print("::error::routes self-test failed: a planted boolean was "
                  f"missed (found {planted})")
            return 1
        # 3. A commented-out BackHandler is not wiring; a doc comment is not
        # a declaration.
        (scratch / f"{IOS_TREE}/NewSheet.swift").write_text(
            "// @State private var showGhost = false\n", encoding="utf-8")
        (scratch / f"{ANDROID_TREE}/NewPanel.kt").write_text(
            "// BackHandler { }\n", encoding="utf-8")
        shell = (scratch / ANDROID_SHELL)
        shell.write_text(shell.read_text(encoding="utf-8").replace(
            "BackHandler(", "// BackHandler(", 1), encoding="utf-8")
        FAILURES = []
        run_checks(scratch)
        if not any("lost BackHandler" in m for m in FAILURES):
            print("::error::routes self-test failed: a commented-out "
                  "BackHandler passed as wiring")
            return 1
        if any("showGhost" in m for m in FAILURES):
            print("::error::routes self-test failed: a commented-out "
                  "declaration was counted")
            return 1
        print("routes self-test ok")
        return 0
    finally:
        FAILURES.clear()
        shutil.rmtree(scratch, ignore_errors=True)


def run_checks(scratch_root):
    """The scan part of main(), pointed at a scratch tree. The registered
    route tables are read from the repo the script itself lives in; the
    scanned trees come from scratch_root."""
    global FAILURES
    live = Path(__file__).resolve().parent.parent
    ios_text = read(live, IOS_ROUTE)
    kt_text = read(live, ANDROID_ROUTE)
    if ios_text:
        cases = swift_cases(ios_text)
        if cases != REGISTERED_IOS:
            FAILURES.append(f"iOS route cases differ: "
                            f"added={sorted(cases - REGISTERED_IOS)} "
                            f"missing={sorted(REGISTERED_IOS - cases)}")
    if kt_text:
        cases = kotlin_cases(kt_text)
        if cases != REGISTERED_ANDROID:
            FAILURES.append(f"Android route cases differ: "
                            f"added={sorted(cases - REGISTERED_ANDROID)} "
                            f"missing={sorted(REGISTERED_ANDROID - cases)}")
    allowed = {"showHint", "showDetails"}
    swift_state = re.compile(
        r"@(?:State|Published)\s+(?:private\s+)?var\s+"
        r"(show[A-Z][A-Za-z0-9_]*|destination|modal)\b")
    kotlin_state = re.compile(
        r"\bvar\s+(show[A-Z][A-Za-z0-9_]*|destination|modal)\s+by\s+remember\b")
    for directory, suffix, pattern in ((IOS_TREE, ".swift", swift_state),
                                       (ANDROID_TREE, ".kt", kotlin_state)):
        for rel in tree_files(scratch_root, directory, suffix):
            text = strip_comments(read(scratch_root, rel))
            bad = [name for name in pattern.findall(text) if name not in allowed]
            if bad:
                FAILURES.append(f"{rel} still declares loose navigation "
                                f"state: {sorted(set(bad))}")
    shell = read(scratch_root, ANDROID_SHELL)
    shell_code = strip_comments(shell) if shell else ""
    if "BackHandler(" not in shell_code:
        FAILURES.append("Shell.kt lost BackHandler")


if __name__ == "__main__":
    sys.exit(main(sys.argv))
