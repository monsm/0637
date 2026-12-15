#!/usr/bin/env python3
"""UI debt ratchet: the counts below are the 2026-11-15 baseline (2458dec),
computed from the code by --update, not copied from prose. A metric with
direction "max" may only stay equal or go DOWN (debt shrinking); "min" may
only stay equal or go UP (guards accumulating). The numbers are honest:
they record today's debt, they do not bless it. docs/UIUX_REFACTOR_2026-11-15.md
owns the plan that drives each metric down.

The ledger is a set of axes, not just numbers: a metric that stops being
computed has left the ratchet, and a metric that appears under a new name
would restart its budget at today's count. Both are refused unless a human
says so explicitly (--retire), so an axis cannot be dropped or renamed
into a fresh budget by editing the code.

Usage: check-ui-baseline.py [repo-root] [--update] [--retire NAME]
       check-ui-baseline.py --self-test
"""
import contextlib
import io
import json
import re
import sys
from pathlib import Path

IOS_DIR = "ios/DuckApp"
KT_DIR = "android/app/src/main/java/ai/duck/microduck"
BASELINE = "contracts/ui-baseline.json"


def read_all(root, directory, suffix):
    out = {}
    for path in sorted((root / directory).rglob(f"*{suffix}")):
        out[str(path.relative_to(root)).replace("\\", "/")] = path.read_text(encoding="utf-8", errors="replace")
    return out


def collect(root):
    swift = read_all(root, IOS_DIR, ".swift")
    kt = read_all(root, KT_DIR, ".kt")
    # The theme files are where literals are allowed to live (UI_TOKENS §7).
    swift_ui = {p: t for p, t in swift.items()
                if not p.endswith(f"{IOS_DIR}/Design/DuckTheme.swift")}
    kt_ui = {p: t for p, t in kt.items()
             if not p.endswith(f"{KT_DIR}/DuckTheme.kt")
             # DuckComponents.kt is where the shared press feedback is
             # IMPLEMENTED: its `indication = null` sits beside a
             # graphicsLayer scale/dim, so it is not missing feedback.
             and not p.endswith(f"{KT_DIR}/DuckComponents.kt")}

    def total(files, pattern, flags=0):
        rx = re.compile(pattern, flags)
        return sum(len(rx.findall(text)) for text in files.values())

    def count_files(files, pattern):
        rx = re.compile(pattern)
        return sum(1 for text in files.values() if rx.search(text))

    def count_lines(files, pattern):
        rx = re.compile(pattern)
        return sum(1 for text in files.values() for line in text.splitlines() if rx.search(line))

    # Motion/haptic token files hold the definitions, not usage sites.
    swift_sites = {p: t for p, t in swift_ui.items()
                   if not p.endswith("/Design/DuckMotion.swift")}
    kt_sites = {p: t for p, t in kt_ui.items() if not p.endswith("/DuckMotion.kt")}

    shell = kt.get(f"{KT_DIR}/Shell.kt", "")
    more_kt = kt.get(f"{KT_DIR}/MoreSheet.kt", "")
    controller = swift.get(f"{IOS_DIR}/DuckController.swift", "")

    return {
        # Fixed-size font literals (dynamic type still broken outside first screen)
        "ios_font_literals": (total(swift_ui, r"\.system\(size:"), "max"),
        "ios_missing_rounded": (sum(1 for t in swift_ui.values()
                                    for line in t.splitlines()
                                    if ".system(size:" in line and "design:" not in line), "max"),
        "android_font_literals": (total(kt_ui, r"fontSize\s*=\s*[0-9]"), "max"),
        # Space and radius literals outside the token layer (0 is a layout
        # decision, not a hand-tuned value).
        "ios_offgrid_spacing": (count_lines(swift_ui, r"\.padding\(\s*(?:\.\w+\s*,\s*)?[1-9]")
                                + count_lines(swift_ui, r"spacing:\s*[1-9]")
                                + count_lines(swift_ui, r"Spacer\(minLength:\s*[1-9]"), "max"),
        "android_offgrid_spacing": (count_lines(kt_ui, r"padding\([^)]*[1-9][0-9]*\.dp")
                                    + count_lines(kt_ui, r"spacedBy\([^)]*[1-9][0-9]*\.dp")
                                    + count_lines(kt_ui, r"Spacer\(Modifier\.height\(\s*[1-9][0-9]*\.dp"), "max"),
        "ios_radius_literals": (count_lines(swift_ui, r"cornerRadius:\s*[0-9]"), "max"),
        "android_radius_literals": (count_lines(kt_ui, r"RoundedCornerShape\(\s*[0-9]"), "max"),
        # Dark mode declared per-view instead of once
        "ios_dark_hardwrites": (total(swift_ui, r"\.preferredColorScheme\(\.dark\)"), "max"),
        # Press feedback suppressed
        "android_press_no_feedback": (total(kt_ui, r"indication\s*=\s*null"), "max"),
        # Scattered modal booleans (Android), roll-call scope: shell + more drawer
        "android_modal_bools": (len(re.findall(r"var\s+show\w+\s+by\s+remember", shell)
                                    + re.findall(r"var\s+show\w+\s+by\s+remember", more_kt)), "max"),
        # God files
        "shell_kt_lines": (shell.count("\n"), "max"),
        "content_view_lines": (swift.get(f"{IOS_DIR}/ContentView.swift", "").count("\n"), "max"),
        "controller_published": (len(re.findall(r"@Published", controller)), "max"),
        # Hand-copied close buttons (iOS only; Android has shared CloseChip)
        "ios_close_button_files": (count_files(swift, r'Image\(systemName: "xmark"\)'), "max"),
        # Colour literals outside a theme file
        "android_color_literals": (total(kt_ui, r"Color\(0x"), "max"),
        "ios_color_literals": (total(swift_ui, r"Color\(red:"), "max"),
        # Inline motion durations outside the token layer (D3: withDuckMotion/
        # DuckMotion and DuckMotion.* are the only homes for a duration).
        "ios_inline_motion": (count_lines(swift_sites, r"\.easeIn\(duration:|\.easeOut\(duration:|\(\.snappy\(|withAnimation\(\.spring"), "max"),
        "android_inline_motion": (count_lines(kt_sites, r"tween\(\s*[0-9]+\)|tween\([0-9]+\)|withMillis"), "max"),
        # The haptic map: every wired moment only adds (D3).
        "haptics_sites": (total(swift_sites, r"DuckHaptics\.")
                          + count_lines(kt_sites, r"DuckHaptics\."), "min"),
        # Guard metrics: these may only grow (a11y, state restoration, back handling)
        "android_remember_saveable": (total(kt, r"rememberSaveable"), "min"),
        "android_back_handler": (total(kt, r"BackHandler"), "min"),
        "a11y_custom_actions": (total(swift, r"accessibilityCustomActions|accessibilityAction\(named:")
                                + total(kt, r"customActions"), "min"),
        "a11y_announcements": (total(swift, r"UIAccessibility\.post")
                               + total(kt, r"\.liveRegion"), "min"),
        "ios_reduce_motion": (total(swift, r"accessibilityReduceMotion"), "min"),
    }


def plan_update(current, previous, retiring=frozenset(), fresh=False):
    """The baseline --update would write, and the reasons it must not write.

    The ratchet never loosens: a "max" metric (debt) may only shrink and a
    "min" metric (coverage) may only grow, so re-baselining cannot silence a
    real failure — the value has to move in the good direction first.

    The metric SET is part of the contract too, so an axis cannot be swapped
    out from under the gate:
      - a name the ledger does not have yet — refuse. A renamed axis would
        restart its budget at today's count, which may be higher than the
        budget the axis had, and a brand-new axis belongs in the ledger with
        a number a human chose. (A ledger that does not exist yet is the one
        case where --update may write the whole set.)
      - a name whose direction changed — refuse: the number would mean the
        opposite;
      - a name that left the code — refuse unless it is retired explicitly
        (--retire), so an axis cannot leave the ratchet by being deleted.
    """
    baseline = {}
    refused = []
    added = sorted(set(current) - set(previous))
    vanished = sorted(set(previous) - set(current))
    if not fresh:
        for name in sorted(retiring & set(current)):
            if name not in vanished:
                refused.append(f"{name} is still computed — it cannot be retired")
        for name, (value, direction) in sorted(current.items()):
            old = previous.get(name)
            if old is not None and old.get("direction") != direction:
                refused.append(f"{name}: direction changed "
                               f"{old.get('direction')} -> {direction} — the "
                               f"number would mean the opposite; change it in "
                               f"{BASELINE} by hand")
        for name in added:
            if name in retiring:
                continue
            value, direction = current[name]
            refused.append(
                f"{name} is not in the ledger yet (it measures {value}, "
                f"{direction}) — add it to {BASELINE} with count {value} and "
                f"direction {direction} by hand; --update will not invent a "
                f"budget, because a rename would look exactly like this and "
                f"would restart the axis's budget at today's count")
        for name in vanished:
            if name in retiring:
                continue
            refused.append(f"{name} is in the ledger but no longer computed — "
                           f"retire it explicitly (--retire {name}) or restore it")
    if refused:
        return baseline, refused
    for name, (value, direction) in sorted(current.items()):
        old = previous.get(name)
        if old is None:
            baseline[name] = {"count": value, "direction": direction}
            continue
        kept = min(value, old["count"]) if direction == "max" else max(value, old["count"])
        # Keep the note a human wrote: it is the record of why this axis has
        # the budget it has.
        entry = dict(old)
        entry["count"] = kept
        entry["direction"] = direction
        baseline[name] = entry
    return baseline, refused


def check_baseline(current, baseline):
    """Every way the tree has drifted away from the recorded ledger."""
    failures = []
    for name, (value, direction) in sorted(current.items()):
        base = baseline.get(name)
        if base is None:
            print(f"??   {name}: {value} ({direction}) — not in the ledger")
            failures.append(f"{name}: not in the ledger — add it to {BASELINE} "
                            f"with count {value} and direction {direction} by "
                            f"hand; --update will not invent a budget")
            continue
        if base.get("direction") != direction:
            failures.append(f"{name}: direction changed "
                            f"{base.get('direction')} -> {direction} — the "
                            "number would mean the opposite")
            continue
        limit, want = base["count"], base["direction"]
        bad = value > limit if want == "max" else value < limit
        mark = "FAIL" if bad else "ok  "
        arrow = "≤" if want == "max" else "≥"
        print(f"{mark} {name}: {value} {arrow} {limit}")
        if bad:
            failures.append(f"{name} grew to {value} (baseline {limit}) — "
                            "this is a debt ratchet; shrink it or re-baseline deliberately")
    for name in sorted(set(baseline) - set(current)):
        failures.append(f"{name}: in the ledger but no longer computed — the "
                        f"axis left the ratchet; restore it or retire it "
                        f"explicitly (--update --retire {name})")
    return failures


def self_test():
    """The ratchet must not be loosened by renaming, by a vanishing axis or
    by a direction flip."""
    current = {
        "debt": (7, "max"),
        "coverage": (5, "min"),
    }
    previous = {
        "debt": {"count": 7, "direction": "max"},
        "coverage": {"count": 5, "direction": "min"},
    }
    # A rename: the axis disappears and a new name appears. The budget must
    # not restart at today's count, so --update refuses.
    renamed = {"debt_v2": (9, "max"), "coverage": (5, "min")}
    baseline, refused = plan_update(renamed, previous)
    if not refused:
        print("::error::ui-baseline self-test failed: a rename was accepted")
        return 1
    if baseline:
        print("::error::ui-baseline self-test failed: a refused update still "
              "produced a baseline")
        return 1
    # A brand-new axis is refused too: its budget belongs to a human, and
    # the ledger row says so.
    added_axis = {"debt": (7, "max"), "coverage": (5, "min"), "new_axis": (3, "max")}
    baseline, refused = plan_update(added_axis, previous)
    if not refused:
        print("::error::ui-baseline self-test failed: a new axis was accepted")
        return 1
    # A ledger that does not exist yet may be written whole.
    baseline, refused = plan_update(added_axis, {}, fresh=True)
    if refused or baseline.get("new_axis", {}).get("count") != 3:
        print("::error::ui-baseline self-test failed: a first ledger could not "
              "be written")
        return 1
    # The clamp never loosens: debt may only shrink, coverage may only grow.
    baseline, refused = plan_update({"debt": (12, "max"), "coverage": (2, "min")}, previous)
    if refused:
        print(f"::error::ui-baseline self-test failed: the clamp refused a "
              f"tightening: {refused}")
        return 1
    if baseline["debt"]["count"] != 7 or baseline["coverage"]["count"] != 5:
        print("::error::ui-baseline self-test failed: the clamp loosened a budget")
        return 1
    # A vanished axis without an explicit retirement is refused; with the
    # retirement it goes away cleanly.
    baseline, refused = plan_update({"coverage": (5, "min")}, previous)
    if not refused:
        print("::error::ui-baseline self-test failed: a vanished axis was accepted")
        return 1
    baseline, refused = plan_update({"coverage": (5, "min")}, previous, {"debt"})
    if refused or "debt" in baseline:
        print("::error::ui-baseline self-test failed: an explicit retirement "
              "was not honoured")
        return 1
    # A direction flip is refused.
    baseline, refused = plan_update({"debt": (7, "min"), "coverage": (5, "min")}, previous)
    if not refused:
        print("::error::ui-baseline self-test failed: a direction flip was accepted")
        return 1
    # The check reports an axis that left the tree.
    with contextlib.redirect_stdout(io.StringIO()):
        failures = check_baseline({"coverage": (5, "min")}, previous)
    if not any("debt" in f for f in failures):
        print("::error::ui-baseline self-test failed: a vanished axis was not reported")
        return 1
    # A note a human wrote survives the update.
    noted = {"debt": {"count": 7, "direction": "max", "note": "why"}}
    baseline, refused = plan_update({"debt": (5, "max")}, noted)
    if baseline["debt"].get("note") != "why":
        print("::error::ui-baseline self-test failed: the note was dropped")
        return 1
    print("ui-baseline self-test ok")
    return 0


def main(argv):
    if "--self-test" in argv:
        return self_test()
    root = Path(argv[1]) if len(argv) > 1 else Path(".")
    # `--update` may lower a metric (record an improvement) and may add a
    # new one, but it must never RAISE a budget: a committer could otherwise
    # re-baseline a regression away with one flag.
    update = "--update" in argv
    retire = {argv[i + 1] for i, a in enumerate(argv)
              if a == "--retire" and i + 1 < len(argv)}
    current = collect(root)
    baseline_path = root / BASELINE
    if update:
        fresh = not baseline_path.exists()
        previous = {}
        if not fresh:
            previous = json.loads(baseline_path.read_text(encoding="utf-8"))
        baseline, refused = plan_update(current, previous, retire, fresh)
        if refused:
            for line in refused:
                print(f"::error::{line}")
            print("::error::the baseline was NOT written")
            return 1
        baseline_path.write_text(json.dumps(baseline, indent=2, sort_keys=True) + "\n", encoding="utf-8")
        print(f"baseline written to {BASELINE} ({len(baseline)} metrics)")
        return 0
    baseline = json.loads(baseline_path.read_text(encoding="utf-8"))
    failures = check_baseline(current, baseline)
    if failures:
        print()
        for line in failures:
            print(f"::error::{line}")
        return 1
    print("UI debt ratchet holds")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
