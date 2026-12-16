#!/usr/bin/env python3
"""UI-scope guard (D0): a push that touches the phone shells must not also
touch the protected core, upstream sources or the policy patch. That is the
mechanical reading of the red line "the duck's 61-dim observation and safety
layer does not change for UI work".

The guard reads the WHOLE pushed range, not only the last commit: a push of
ten commits must not pass on its final commit alone. On a push event the
workflow passes `github.event.before` and the range is before..HEAD. When
that sha is missing or all-zero (a branch's first push, a force push) the
range is resolved from the merge base with the default branch, so the
earlier commits of the push are still read; only when no base can be
resolved at all does the guard fall back to HEAD^, and the log says so.

A commit that touches only core/ is fine (core work is allowed); the guard
fires only when UI paths and protected paths appear in the same push.

Exemption: a line `[scope-exempt: <reason>]` in a commit message of the
pushed range, with a reason of at least eight characters. The reason is
printed, so the exemption is visible in the log instead of silent. The
exemption is looked for across the whole range, not only its last commit.

Usage: check-ui-scope.py [repo-root] [before-sha]
       check-ui-scope.py --self-test
"""
import subprocess
import sys
from pathlib import Path

UI_PREFIXES = ("ios/DuckApp/", "ios/DuckUITests/", "ios/DuckTests/",
               "android/app/src/main/java/ai/duck/microduck/",
               "android/app/src/test/java/ai/duck/microduck/")
PROTECTED_PREFIXES = ("core/", "upstream/", "patches/", "policies/")
# Where the default branch may live, in the order tried. contracts.yml
# checks the repo out with fetch-depth: 0, so origin/<default> is there.
DEFAULT_BRANCHES = ("origin/main", "origin/master", "main", "master")
FALLBACK_DESC = "HEAD^..HEAD (fallback: no pushed range could be resolved)"


def git(root, *args):
    return subprocess.run(["git", "-C", str(root), *args],
                          capture_output=True, text=True)


def usable_before(before):
    """A before-sha the diff can actually start from."""
    return bool(before) and len(before) == 40 and set(before) != {"0"}


def resolve_base(root, before, event="push"):
    """(description, files) of the pushed range.

    A real before-sha wins. Otherwise the merge base with the default branch
    is the base of everything the branch adds — the range GitHub does not
    name on a first push or a force push.

    A workflow_dispatch has no pushed range at all: the run was asked for
    by hand, on a branch that was already reviewed. Reading the whole
    branch there would judge commits that were each judged when they were
    pushed, and every dispatch would be red for the branch it sits on. The
    last commit is what a dispatch can say anything about.
    """
    if event != "push":
        diff = git(root, "diff", "--name-only", "HEAD^", "HEAD")
        if diff.returncode == 0:
            return "HEAD^..HEAD (a dispatch judges the last commit only)", diff.stdout
    if usable_before(before):
        diff = git(root, "diff", "--name-only", before, "HEAD")
        if diff.returncode == 0:
            return f"{before}..HEAD", diff.stdout
    for ref in DEFAULT_BRANCHES:
        verify = git(root, "rev-parse", "--verify", "--quiet", ref)
        if verify.returncode != 0:
            continue
        base = git(root, "merge-base", "HEAD", ref)
        if base.returncode == 0:
            base_sha = base.stdout.strip()
            diff = git(root, "diff", "--name-only", base_sha, "HEAD")
            if diff.returncode == 0:
                return f"merge-base({ref})..HEAD", diff.stdout
            break
    # No base at all (a history rewritten under the guard's feet): the last
    # commit is what is left to read, and the log says which range was used.
    diff = git(root, "diff", "--name-only", "HEAD^", "HEAD")
    if diff.returncode != 0:
        return None, None
    return FALLBACK_DESC, diff.stdout


def exemption(root, base_desc):
    """The first non-empty scope-exempt reason in the pushed range."""
    if not base_desc:
        return None
    # The range description names what was diffed; the log range is the
    # commits before the two dots, with the merge-base() wrapper peeled off.
    start = base_desc.split("..")[0]
    if start.startswith("merge-base(") and ")" in start:
        start = start[len("merge-base("):start.index(")")]
    log = git(root, "log", "--format=%B", f"{start}..HEAD")
    message = log.stdout if log.returncode == 0 else ""
    if not message:
        # No range (first push, force push, dispatch) or a range git cannot
        # walk: the last commit is what is left to read.
        message = git(root, "log", "-1", "--format=%B").stdout
    for line in message.splitlines():
        marker = "[scope-exempt:"
        at = line.find(marker)
        if at < 0:
            continue
        end = line.find("]", at)
        reason = line[at + len(marker):end if end > 0 else None].strip()
        # A message that documents the marker (`[scope-exempt: <reason>]`)
        # must not exempt itself: the placeholder is not a reason.
        if len(reason) >= 8 and not (reason.startswith("<") and reason.endswith(">")):
            return reason
    return None


def main(argv):
    if "--self-test" in argv:
        return self_test()
    root = Path(argv[1]) if len(argv) > 1 else Path(".")
    before = argv[2] if len(argv) > 2 else None
    # The event decides what a range means: a push names one, a dispatch
    # does not.
    event = argv[3] if len(argv) > 3 else "push"
    base_desc, text = resolve_base(root, before, event)
    if base_desc is None:
        print("check-ui-scope: no parent commit (first commit) — pass")
        return 0
    print(f"check-ui-scope: reading {base_desc}")
    changed = [line.strip().replace("\\", "/") for line in text.splitlines() if line.strip()]
    ui = [f for f in changed if f.startswith(UI_PREFIXES)]
    protected = [f for f in changed if f.startswith(PROTECTED_PREFIXES)]
    if not ui or not protected:
        print(f"check-ui-scope: {len(ui)} UI file(s), {len(protected)} protected file(s) — pass")
        return 0
    reason = exemption(root, base_desc)
    if reason:
        print(f"check-ui-scope: protected files carried by an explicit scope exemption — {reason}")
        return 0
    print("::error::this push touches both the phone shells and protected paths:")
    for f in protected:
        print(f"  protected: {f}")
    print("Split the batch, or add a `[scope-exempt: <reason>]` line to a commit message.")
    return 1


def self_test():
    """A sha GitHub does not name must not shrink the range to one commit."""
    root = Path(".")
    desc, files = resolve_base(root, None)
    if desc is None or files is None:
        print("::error::ui-scope self-test failed: no range could be resolved "
              "in this checkout")
        return 1
    if desc == FALLBACK_DESC:
        print("::error::ui-scope self-test failed: fell back to HEAD^ although "
              "a default branch exists")
        return 1
    if not files.strip():
        print("::error::ui-scope self-test failed: the resolved range is empty")
        return 1
    # A dispatch judges the last commit only: the branch was reviewed when
    # it was pushed, and a hand-triggered run must not re-judge it.
    dispatch_desc, dispatch_files = resolve_base(root, None, "workflow_dispatch")
    if dispatch_desc is None or dispatch_files is None:
        print("::error::ui-scope self-test failed: a dispatch resolved no range")
        return 1
    if not dispatch_desc.startswith("HEAD^..HEAD"):
        print("::error::ui-scope self-test failed: a dispatch read the whole "
              f"branch ({dispatch_desc})")
        return 1
    print(f"ui-scope self-test ok (resolved {desc}, {len(files.splitlines())} files)")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
