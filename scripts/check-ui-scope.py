#!/usr/bin/env python3
"""UI-scope guard (D0): a push that touches the phone shells must not also
touch the protected core, upstream sources or the policy patch. That is the
mechanical reading of the red line "the duck's 61-dim observation and safety
layer does not change for UI work".

The guard reads the WHOLE pushed range, not only the last commit: a push of
ten commits used to pass on its last one alone, which made the gate a
formality. On a push event the workflow passes `github.event.before`; with no
range available (first push, force push, dispatch) it falls back to HEAD^.

A commit that touches only core/ is fine (core work is allowed); the guard
fires only when UI paths and protected paths appear in the same push.

Exemption: a line `[scope-exempt: <reason>]` in a commit message of the
pushed range, with a reason of at least eight characters. The reason is
printed, so the exemption is visible in the log instead of silent.

Usage: check-ui-scope.py [repo-root] [before-sha]
"""
import subprocess
import sys
from pathlib import Path

UI_PREFIXES = ("ios/DuckApp/", "ios/DuckUITests/", "ios/DuckTests/",
               "android/app/src/main/java/ai/duck/microduck/",
               "android/app/src/test/java/ai/duck/microduck/")
PROTECTED_PREFIXES = ("core/", "upstream/", "patches/", "policies/")


def git(root, *args):
    return subprocess.run(["git", "-C", str(root), *args],
                          capture_output=True, text=True)


def changed_files(root, before):
    """Every file the pushed range touched, with a HEAD^ fallback."""
    if before and set(before) != {"0"} and len(before) == 40:
        diff = git(root, "diff", "--name-only", before, "HEAD")
        if diff.returncode == 0:
            return diff.stdout
    diff = git(root, "diff", "--name-only", "HEAD^", "HEAD")
    if diff.returncode != 0:
        return None
    return diff.stdout


def exemption(root, before):
    """The first non-empty scope-exempt reason in the pushed range."""
    message = ""
    if before and set(before) != {"0"} and len(before) == 40:
        message = git(root, "log", "--format=%B", f"{before}..HEAD").stdout
    if not message:
        # No range (first push, force push, dispatch) or a range git cannot
        # walk: the last commit is what is left to read.
        message = git(root, "log", "-1", "--format=%B").stdout
    for line in message.splitlines():
        marker = "[scope-exempt:"
        start = line.find(marker)
        if start < 0:
            continue
        end = line.find("]", start)
        reason = line[start + len(marker):end if end > 0 else None].strip()
        # A message that documents the marker (`[scope-exempt: <reason>]`)
        # must not exempt itself: the placeholder is not a reason.
        if len(reason) >= 8 and not (reason.startswith("<") and reason.endswith(">")):
            return reason
    return None


def main(argv):
    root = Path(argv[1]) if len(argv) > 1 else Path(".")
    before = argv[2] if len(argv) > 2 else None
    text = changed_files(root, before)
    if text is None:
        print("check-ui-scope: no parent commit (first commit) — pass")
        return 0
    changed = [line.strip().replace("\\", "/") for line in text.splitlines() if line.strip()]
    ui = [f for f in changed if f.startswith(UI_PREFIXES)]
    protected = [f for f in changed if f.startswith(PROTECTED_PREFIXES)]
    if not ui or not protected:
        print(f"check-ui-scope: {len(ui)} UI file(s), {len(protected)} protected file(s) — pass")
        return 0
    reason = exemption(root, before)
    if reason:
        print(f"check-ui-scope: protected files carried by an explicit scope exemption — {reason}")
        return 0
    print("::error::this push touches both the phone shells and protected paths:")
    for f in protected:
        print(f"  protected: {f}")
    print("Split the batch, or add a `[scope-exempt: <reason>]` line to a commit message.")
    return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
