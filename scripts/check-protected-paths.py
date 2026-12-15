#!/usr/bin/env python3
"""Hold the duck's fidelity-carrying files: a push that touches them fails
until the commit message says a human reviewed the change.

The 61-dim observation, the actuator model and the safety logic live in a
small set of core files plus the vendored upstream. A UI/UX batch must
never change their semantics; a legit core bug fix (there is a history of
them) is allowed, but it must say so where the log can see it: a line
`[protected-reviewed: <reason>]` (reason >= 8 chars, a placeholder does not
count) in the message of any commit of the pushed range, or in the message
this run is given via --reviewed, and the reason is echoed. A review that
leaves no trace is a review that did not happen.

On push events the workflow passes `github.event.before`; when that sha is
missing or all-zero (first push of a branch, force push) the range is
resolved from the merge base with the default branch, the same way
check-ui-scope.py does it. A diff that cannot be computed fails closed: a
monitor that exits green when it saw nothing is the hole this gate exists
to close.

Usage: check-protected-paths.py [repo-root] [before-sha] [--reviewed REASON]
       check-protected-paths.py --self-test
"""
import subprocess
import sys
from pathlib import Path

# Files carrying the 61-dim observation, MuJoCo physics, the BAM actuator
# model, or the safety state machine. ui/ does NOT belong here (shader
# uniforms and look flags are presentation).
PROTECTED = [
    "core/duck-mobile-core/src/sensors.rs",
    "core/duck-mobile-core/src/mujoco.rs",
    "core/duck-mobile-core/src/runtime.rs",
    "core/duck-mobile-core/src/control.rs",
    "core/duck-mobile-core/src/bam.rs",
    "core/duck-mobile-core/src/pickup.rs",
    "upstream/",
    "policies/",
]
DEFAULT_BRANCHES = ("origin/main", "origin/master", "main", "master")
MARKER = "[protected-reviewed:"
MIN_REASON = 8


def git(root, *args):
    return subprocess.run(["git", "-C", str(root), *args],
                          capture_output=True, text=True)


def usable_before(before):
    return bool(before) and len(before) == 40 and set(before) != {"0"}


def resolve_base(root, before):
    """(start-ref, description) of the pushed range, the way
    check-ui-scope.py resolves it."""
    if usable_before(before):
        # The before-sha is only a real base when the range it names
        # can be diffed: after a force push the sha is gone and the
        # diff fails, so the merge base is used instead of a range that
        # can never be read.
        if git(root, "diff", "--name-only", before, "HEAD").returncode == 0:
            return before, f"{before}..HEAD"
    for ref in DEFAULT_BRANCHES:
        if git(root, "rev-parse", "--verify", "--quiet", ref).returncode != 0:
            continue
        base = git(root, "merge-base", "HEAD", ref)
        if base.returncode == 0:
            return base.stdout.strip(), f"merge-base({ref})..HEAD"
    return None, None


def marker_in(message):
    """A real review reason inside a commit message, or None."""
    for line in message.splitlines():
        at = line.find(MARKER)
        if at < 0:
            continue
        end = line.find("]", at)
        reason = line[at + len(MARKER):end if end > 0 else None].strip()
        # A message that documents the marker must not review itself: the
        # placeholder is not a reason.
        if len(reason) >= MIN_REASON and not (reason.startswith("<") and reason.endswith(">")):
            return reason
    return None


def reviewed_reason(root, start):
    """The first real review reason in the pushed range's messages."""
    log = git(root, "log", "--format=%B", f"{start}..HEAD")
    if log.returncode == 0:
        reason = marker_in(log.stdout)
        if reason:
            return reason
    reason = marker_in(git(root, "log", "-1", "--format=%B").stdout)
    return reason


def self_test():
    """The marker parser and the fail-closed path."""
    # A real reason passes, a placeholder does not, a short one does not.
    if marker_in("[protected-reviewed: shove bound re-checked with core]") != \
            "shove bound re-checked with core":
        print("::error::protected-paths self-test failed: a real reason was not read")
        return 1
    if marker_in("[protected-reviewed: <reason>]") is not None:
        print("::error::protected-paths self-test failed: the placeholder passed")
        return 1
    if marker_in("[protected-reviewed: short]") is not None:
        print("::error::protected-paths self-test failed: a short reason passed")
        return 1
    if marker_in("no marker here") is not None:
        print("::error::protected-paths self-test failed: a marker was invented")
        return 1
    print("protected-paths self-test ok")
    return 0


def main(argv):
    if "--self-test" in argv:
        return self_test()
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    # contracts.yml calls this as `check-protected-paths.py . ${{ before }}`;
    # the second positional is the before-sha, and `--reviewed REASON` is the
    # manual override for a run where the review is recorded outside git.
    # The --reviewed value is taken first and skipped in the positional scan,
    # so a reason text can never be mistaken for the before-sha.
    run_reason = None
    scan = []
    rest = argv[1:]
    for i, a in enumerate(rest):
        if a == "--reviewed":
            if i + 1 < len(rest):
                run_reason = rest[i + 1]
            continue
        if i > 0 and rest[i - 1] == "--reviewed":
            continue
        scan.append(a)
    root = Path(scan[0]) if scan else Path(".")
    before_sha = scan[1] if len(scan) > 1 else None
    start, desc = resolve_base(root, before_sha)
    if start is None:
        print("::error::protected-paths: no range could be resolved "
              "(no before-sha, no default branch) - nothing was verified")
        return 1
    diff = git(root, "diff", "--name-only", start, "HEAD")
    if diff.returncode != 0:
        print(f"::error::protected-paths: diff over {desc} is unavailable "
              "(shallow clone?) - the gate cannot see what it must guard")
        return 1
    touched = [line.strip() for line in diff.stdout.splitlines() if line.strip()]
    hits = [f for f in touched for p in PROTECTED if f.startswith(p) or f == p]
    if not hits:
        print(f"protected-paths: {len(touched)} files changed over {desc}, "
              "none in protected territory")
        return 0
    print(f"protected-paths: {len(hits)} fidelity-carrying files changed over {desc}:")
    for f in hits:
        print(f"protected-paths:   {f}")
    reason = run_reason or reviewed_reason(root, start)
    if reason:
        print(f"protected-paths: reviewed — {reason}")
        return 0
    print("::error::protected-paths: the fidelity-carrying files above changed "
          "without a recorded review. Add `[protected-reviewed: <reason>]` "
          "(reason >= 8 chars) to a commit message of the range, or pass "
          "--reviewed REASON, with what was checked and by whom.")
    return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
