#!/usr/bin/env python3
"""Hold the IA 4x4 reorder to the contract in contracts/features.yaml.

The boss ruled (2026-11-16, docs/UIUX_REFACTOR_2026-11-15.md section 9-1):
the features table is the single source of truth for the entry reorder,
groups are frozen to the chosen scheme, every destination page carries
<= 6 controls, and both phones' entries must correspond one-to-one. The
build order is "contract red first, then move the entries" - so this gate
is EXPECTED to be red until the UI is actually regrouped, and green only
when the shells match the table.

  1. Internal consistency of features.yaml itself (always checkable):
     - 4 groups, first-layer rows <= 16 budget;
     - every destination page declares controls <= 6 (the boss's cap);
     - the feature ledger is complete: every feature has zh/group/page/
       conform_b4/ios/android, unique ids, no dangling page references;
     - not-implemented rows carry a reason (no silent gaps, FIDELITY 0.1);
     - ensemble/chorus/gifts carry an enabled_when peer gate (visible but
       disabled with no neighbours - never vanished, IA-4);
     - exactly one feature sits on the time bar (rewind-play, the one
       citable precedent, UI_B4_PLAN.md 5:116).

  2. The contract measured against the actual UI (the red-first half):
     - the iOS MoreSheet drawer row count must be <= 16;
     - every feature marked implemented on an end must have its anchor
       (from contracts/ui-entries.json) present in that end's sources. The
       anchor file is read where the ledger says it is, so an anchor can
       never be skipped by living in a file this script does not know.
     - a first-layer door (play-more, duck-panel, tools) carries its own
       ledger row, so its entry point is checked against the drawer row
       itself instead of riding on the page's entries.

Requires PyYAML (preinstalled on ubuntu-latest CI runners and locally).

Usage: check-ui-features.py [repo-root]
"""
import json
import re
import sys
from pathlib import Path

import yaml

FEATURES = "contracts/features.yaml"
ENTRIES = "contracts/ui-entries.json"
IOS_MORE = "ios/DuckApp/MoreSheet.swift"
ANDROID_MORE = "android/app/src/main/java/ai/duck/microduck/MoreSheet.kt"
DRAWER_BUDGET = 16
PAGE_CAP = 6
GROUP_COUNT = 4
LEDGER_TOTAL = 48  # 22 + extensions + 2 no-ui（2026-11-19 H2 增「教它说话」、K2 增「日子」、S1 增「深度障碍」「声音摸摸」；2026-11-25 增「舞台道具」「玩一玩小游戏」）
TIME_BAR_ID = "rewind-play"
NEIGHBOUR_GATED = {"ensemble", "chorus", "gifts"}

FAILURES = []


def fail(msg):
    FAILURES.append(msg)


def check_yaml_consistency(cfg):
    meta = cfg.get("meta", {})
    if meta.get("groups") != GROUP_COUNT:
        fail(f"meta.groups must be {GROUP_COUNT}, got {meta.get('groups')}")

    rows_budget = meta.get("first_layer_budget_rows")
    groups = cfg.get("groups", [])
    if len(groups) != GROUP_COUNT:
        fail(f"exactly {GROUP_COUNT} groups expected, got {len(groups)}")
    groups_used = []
    declared = 0
    for g in groups:
        gid = g.get("id")
        groups_used.append(gid)
        rows = g.get("rows")
        if not isinstance(rows, list):
            fail(f"group '{gid}' rows must be a list of row ids")
            continue
        declared += len(rows)
        if len(rows) > 4:
            fail(f"group '{gid}' has {len(rows)} first-layer rows, budget is <=4")
        if not g.get("destination"):
            fail(f"group '{gid}' missing destination page")
    if rows_budget is not None and declared > rows_budget:
        fail(f"first-layer rows {declared} exceed budget {rows_budget}")

    pages = cfg.get("pages", [])
    page_ids = {p.get("id") for p in pages}
    # The boss's cap is the contract's own number, not something a page may
    # raise for itself: a page that carries its own max_controls would let
    # the file that has to obey the cap also lift it.
    cap = meta.get("per_page_max_controls", PAGE_CAP)
    if cap != PAGE_CAP:
        fail(f"meta.per_page_max_controls must be {PAGE_CAP}, got {cap}")
    for p in pages:
        pid = p.get("id")
        if p.get("group") not in groups_used and p.get("group") != "none":
            fail(f"page '{pid}' references unknown group '{p.get('group')}'")
        if "max_controls" in p:
            fail(f"page '{pid}' sets its own max_controls — the cap is "
                 f"meta.per_page_max_controls ({PAGE_CAP}), not a page's own")
        ctrl = p.get("controls")
        if ctrl is None:
            fail(f"page '{pid}' missing controls count")
        elif ctrl > cap:
            fail(f"page '{pid}' has {ctrl} controls, boss cap is {cap}")
        if not p.get("entries"):
            fail(f"page '{pid}' has no entries")

    seen = set()
    all_ids = set()
    for f in cfg.get("features", []):
        fid = f.get("id")
        if not fid:
            fail("feature without id")
            continue
        all_ids.add(fid)
        if fid in seen:
            fail(f"duplicate feature id '{fid}'")
        seen.add(fid)
        for field in ("zh", "conform_b4", "ios", "android"):
            if field not in f:
                fail(f"feature '{fid}' missing '{field}'")
        for end in ("ios", "android"):
            if f.get(end) == "not-implemented" and not f.get("reason"):
                fail(f"feature '{fid}' is not-implemented on {end} but has no reason")
        page = f.get("page")
        if page and page not in ("time-bar", "none") and page not in page_ids:
            fail(f"feature '{fid}' page '{page}' is not a declared page")
        if fid in NEIGHBOUR_GATED and not f.get("enabled_when"):
            fail(f"feature '{fid}' must carry an enabled_when peer gate "
                 "(visible but disabled with no neighbours)")

    timebar = [f["id"] for f in cfg.get("features", []) if f.get("page") == "time-bar"]
    if timebar != [TIME_BAR_ID]:
        fail(f"exactly '{TIME_BAR_ID}' may sit on the time bar, saw {timebar}")

    if len(cfg.get("features", [])) != LEDGER_TOTAL:
        fail(f"ledger must hold {LEDGER_TOTAL} rows, got {len(cfg.get('features', []))}")

    for p in pages:
        for eid in p.get("entries", []):
            if eid not in all_ids:
                fail(f"page '{p.get('id')}' lists unknown feature '{eid}'")


def drawer_rows(root, rel, pattern):
    """The first-layer drawer rows of one end."""
    path = root / rel
    if not path.exists():
        fail(f"{rel} missing")
        return None
    return len(re.findall(pattern, path.read_text(encoding="utf-8")))


def check_ui_matches(cfg, root):
    # The drawer must carry one row per first-layer row the contract
    # declares, so a door cannot lose its entry point in the drawer and
    # leave every static gate green.
    declared = sum(len(g.get("rows") or []) for g in cfg.get("groups", []))
    for rel, pattern in ((IOS_MORE, r'id:\s*"more-'),
                          (ANDROID_MORE, r'tag\s*=\s*"more-')):
        rows = drawer_rows(root, rel, pattern)
        if rows is None:
            continue
        if rows != declared:
            fail(f"{rel} has {rows} drawer rows, the contract declares "
                 f"{declared} first-layer rows — a row was added or lost")
        if rows > DRAWER_BUDGET:
            fail(f"{rel} has {rows} rows, budget is {DRAWER_BUDGET} "
                 "(contract-first: red until the reorder lands)")

    entries_path = root / ENTRIES
    if not entries_path.exists():
        fail(f"{ENTRIES} missing (anchor map needed for correspondence)")
        return
    entries = {r["id"]: r for r in json.loads(
        entries_path.read_text(encoding="utf-8")).get("rows", [])}

    # The anchor file is read where the ledger says it is, not from a list of
    # files this script happens to know: an anchor in a file that is not in
    # that list used to be skipped silently, so the entry it promised was
    # never verified.
    sources = {}

    def source(rel):
        if rel not in sources:
            path = root / rel
            if not path.exists():
                sources[rel] = None
            else:
                sources[rel] = path.read_text(encoding="utf-8", errors="replace")
        return sources[rel]

    # The features that open a page, so a door can be verified through the
    # entries of the page it opens.
    page_entries = {}
    for p in cfg.get("pages", []):
        page_entries[p.get("id")] = [e for e in p.get("entries", [])]
    by_id = {f.get("id"): f for f in cfg.get("features", [])}

    def rows_for_id(fid):
        """The ledger rows that carry this feature's entry points. A feature
        may name the rows it lives in (ledger_ids) instead of having one of
        its own."""
        ids = [fid] + list((by_id.get(fid) or {}).get("ledger_ids", []))
        return [entries[i] for i in ids if i in entries]

    for f in cfg.get("features", []):
        fid = f["id"]
        if f.get("page") in (None, "none"):
            # A feature with no page in the IA: it has no first-layer entry
            # point to verify here.
            continue
        if f.get("door"):
            # A door is the first-layer row that opens a page. It has no
            # entry of its own in the ledger, so it is carried by the entries
            # of the page it opens — every one of them must be anchored on
            # both ends. When the ledger does carry a row for the door, that
            # row is the one that must be anchored.
            ids = [fid] if fid in entries else page_entries.get(f.get("page"), [])
        else:
            ids = [fid]
        rows = []
        for i in ids:
            found = rows_for_id(i)
            if not found:
                where = (f" of page '{f.get('page')}'" if f.get("door") else "")
                fail(f"feature '{fid}': entry '{i}'{where} has no row in "
                     f"{ENTRIES} — the entry point is unverified")
                continue
            rows.extend(found)
        for end in ("ios", "android"):
            if f.get(end) != "implemented":
                continue
            for row in rows:
                cell = row.get(end) or {}
                anchor = cell.get("anchor")
                if not anchor:
                    fail(f"feature '{fid}': row '{row.get('id')}' is implemented "
                         f"on {end} but carries no anchor")
                    continue
                fpath, pat = anchor[0], anchor[1]
                text = source(fpath)
                if text is None:
                    fail(f"feature '{fid}': anchor file {fpath} is missing")
                    continue
                if not re.search(pat, text):
                    fail(f"feature '{fid}' anchor '{pat}' missing in {fpath} ({end})")


def main(argv):
    positional = [a for a in argv[1:] if not a.startswith("--")]
    root = Path(positional[0]) if positional else Path(".")
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    if "--self-test" in argv:
        return self_test(root)
    cfg_path = root / FEATURES
    if not cfg_path.exists():
        print(f"::error::{FEATURES} missing")
        return 1
    cfg = yaml.safe_load(cfg_path.read_text(encoding="utf-8"))

    check_yaml_consistency(cfg)
    check_ui_matches(cfg, root)

    if FAILURES:
        for m in FAILURES:
            print(f"UI-FEATURES {m}")
        print(f"::error::{len(FAILURES)} UI-feature contract violations "
              "(features.yaml is the single source of truth; fix the UI to "
              "match, not the table)")
        return 1
    print("features.yaml contract holds: 4 groups x <=16 rows, pages <=6 "
          "controls, ledger complete, entries correspond")
    return 0


def self_test(root):
    """The gates this script adds, checked against a knowingly broken copy of
    the contract data, so a future edit cannot silently weaken them."""
    import shutil
    import tempfile
    scratch = Path(tempfile.mkdtemp(prefix="ui-features-selftest-"))
    try:
        for rel in ("contracts", "scripts", "ios/DuckApp",
                    "android/app/src/main/java/ai/duck/microduck"):
            (scratch / rel).mkdir(parents=True)
        shutil.copy(root / FEATURES, scratch / FEATURES)
        shutil.copy(Path(__file__), scratch / "scripts/check-ui-features.py")
        for source, dest in (
                (root / ENTRIES, scratch / ENTRIES),):
            if source.exists():
                shutil.copy(source, dest)
        for tree, suffix in ((root / "ios/DuckApp", ".swift"),
                             (root / "android/app/src/main/java/ai/duck/microduck", ".kt")):
            if tree.is_dir():
                for f in tree.glob(f"*{suffix}"):
                    shutil.copy(f, scratch / str(f.relative_to(root)))
        global FAILURES
        # 1. The live contract data must hold as it is.
        FAILURES = []
        cfg = yaml.safe_load((scratch / FEATURES).read_text(encoding="utf-8"))
        check_yaml_consistency(cfg)
        check_ui_matches(cfg, scratch)
        if FAILURES:
            print("::error::ui-features self-test failed: the live contract "
                  f"data does not hold: {FAILURES[:3]}")
            return 1
        # 2. A page that raises its own cap must be refused.
        FAILURES = []
        text = (scratch / FEATURES).read_text(encoding="utf-8")
        broken = text.replace(
            "  - id: tools\n    group: duck\n    zh: 工具\n    controls: 6",
            "  - id: tools\n    group: duck\n    zh: 工具\n    controls: 6\n"
            "    max_controls: 9", 1)
        if broken == text:
            print("::error::ui-features self-test failed: the tools page row "
                  "was not found to break")
            return 1
        (scratch / FEATURES).write_text(broken, encoding="utf-8")
        check_yaml_consistency(yaml.safe_load(broken))
        check_ui_matches(yaml.safe_load(broken), scratch)
        if not any("max_controls" in m for m in FAILURES):
            print("::error::ui-features self-test failed: a page raising its "
                  "own cap passed")
            return 1
        # 3. A renamed anchor must be caught. The door now carries its
        # own ledger row, so the drawer row it names is checked like any
        # other entry point.
        FAILURES = []
        (scratch / FEATURES).write_text(text, encoding="utf-8")
        entries_text = (scratch / ENTRIES).read_text(encoding="utf-8")
        renamed = entries_text.replace('"more-playmore"',
                                   '"more-playmore-renamed"', 1)
        if renamed == entries_text:
            print("::error::ui-features self-test failed: the door anchor "
                  "was not found to rename")
            return 1
        (scratch / ENTRIES).write_text(renamed, encoding="utf-8")
        check_ui_matches(yaml.safe_load(text), scratch)
        if not any("more-playmore-renamed" in m for m in FAILURES):
            print("::error::ui-features self-test failed: a renamed anchor "
                  "passed")
            return 1
        print("ui-features self-test ok")
        return 0
    finally:
        FAILURES.clear()
        shutil.rmtree(scratch, ignore_errors=True)


if __name__ == "__main__":
    sys.exit(main(sys.argv))
