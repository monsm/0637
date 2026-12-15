#!/usr/bin/env python3
"""Run the GitHub Actions workflows and report what they said.

The repository's four workflows (core, iOS, android, contracts) are the
only compilers this project has: a phone shell that does not compile is
caught by CI, not by a laptop. This script dispatches them, waits, and
prints the conclusion of every step that failed, with the offending log
lines. It reads the credential the same way git does, so it needs no
token in the environment and never writes one down.

Usage:
  scripts/ci.py run [--ref REF] [--timeout SECONDS]
  scripts/ci.py status
  scripts/ci.py logs <run-id> [path-suffix]

`run` dispatches all four workflows on REF (default: the current branch),
waits for them, and exits non-zero if any of them failed — or if any never
produced a completed run, so a timeout is not read as a pass. It matches
runs by the remote branch's head commit, the one a dispatch actually runs.
`logs` fetches the log lines that matter from the failing step of a run, so
the diagnosis does not need a browser.
"""
import argparse
import json
import re
import subprocess
import sys
import time
import urllib.error
import urllib.request

REPO = "monsm/0637"
API = f"https://api.github.com/repos/{REPO}"
WORKFLOWS = {
    "core": "core.yml",
    "ios": "ios.yml",
    "android": "android.yml",
    "contracts": "contracts.yml",
}


def token():
    """The credential git already has, read the same way git reads it."""
    filled = subprocess.run(
        ["git", "credential", "fill"],
        input="protocol=https\nhost=github.com\n\n",
        capture_output=True,
        text=True,
    )
    for line in filled.stdout.splitlines():
        if line.startswith("password="):
            return line.split("=", 1)[1].strip()
    raise SystemExit("error: no GitHub credential found for github.com")


def api(path, method="GET", body=None):
    headers = {
        "User-Agent": "duck-ci",
        "Authorization": f"Bearer {token()}",
        "Accept": "application/vnd.github+json",
    }
    data = json.dumps(body).encode() if body is not None else None
    request = urllib.request.Request(API + path, data=data, headers=headers, method=method)
    with urllib.request.urlopen(request, timeout=90) as response:
        raw = response.read()
    return json.loads(raw) if raw else {}


def api_bytes(path):
    """A binary endpoint that answers with a redirect to a blob."""
    headers = {
        "User-Agent": "duck-ci",
        "Authorization": f"Bearer {token()}",
        "Accept": "application/vnd.github+json",
    }
    request = urllib.request.Request(API + path, headers=headers)

    class NoRedirect(urllib.request.HTTPRedirectHandler):
        def redirect_request(self, req, fp, code, msg, headers, newurl):
            raise urllib.error.HTTPError(req.full_url, code, newurl, headers, fp)

    opener = urllib.request.build_opener(NoRedirect)
    try:
        with opener.open(request, timeout=90) as response:
            return response.read()
    except urllib.error.HTTPError as error:
        if error.code not in (301, 302, 303, 307, 308):
            raise
        location = error.headers.get("Location")
    with urllib.request.urlopen(urllib.request.Request(location), timeout=180) as response:
        return response.read()


def workflow_id(name):
    for workflow in api("/actions/workflows").get("workflows", []):
        if workflow["path"].endswith(WORKFLOWS[name]):
            return workflow["id"]
    raise SystemExit(f"error: workflow {name} not found")


def dispatch(name, ref):
    request = urllib.request.Request(
        f"{API}/actions/workflows/{workflow_id(name)}/dispatches",
        data=json.dumps({"ref": ref}).encode(),
        headers={
            "User-Agent": "duck-ci",
            "Authorization": f"Bearer {token()}",
            "Accept": "application/vnd.github+json",
        },
        method="POST",
    )
    with urllib.request.urlopen(request, timeout=90):
        pass


def runs_for(sha, since):
    found = []
    for run in api("/actions/runs?per_page=100").get("workflow_runs", []):
        head = run["head_sha"]
        # A dispatch runs the branch's head, so `main` resolves the ref to
        # that commit first. A short sha (a user typing one) still matches by
        # prefix; anything shorter than a full sha must.
        matches = head == sha if len(sha) >= 40 else head.startswith(sha)
        if matches and run["created_at"] >= since:
            found.append(run)
    return found


def resolve(ref):
    """The commit a dispatch of REF will run.

    `main` used to hand the branch name straight to `runs_for`, which
    compared it with each run's `head_sha` — so nothing ever matched, `wait`
    sat out its whole timeout, and the command exited 0 having observed no
    workflow at all. A workflow_dispatch runs the remote branch's head, not
    this checkout's, so the commit is read from the API.
    """
    if re.fullmatch(r"[0-9a-fA-F]{7,40}", ref):
        return ref.lower()
    try:
        return api(f"/git/ref/heads/{ref}")["object"]["sha"]
    except (KeyError, TypeError, urllib.error.HTTPError):
        # A tag, or a ref the ref endpoint does not answer for: ask the
        # commits endpoint instead.
        return api(f"/commits/{ref}")["sha"]


def report(run):
    """Every step of a run that did not succeed, with its number."""
    problems = []
    for job in api(f"/actions/runs/{run['id']}/jobs").get("jobs", []):
        for step in job.get("steps", []):
            if step["conclusion"] not in ("success", "skipped", None):
                problems.append((job["name"], step["number"], step["name"], step["conclusion"]))
    return problems


def wait(sha, since, timeout):
    deadline = time.time() + timeout
    seen = {}
    while time.time() < deadline:
        current = runs_for(sha, since)
        for run in current:
            seen[run["id"]] = run
        expected = {WORKFLOWS[name] for name in WORKFLOWS}
        finished = {
            run["path"].rsplit("/", 1)[-1]
            for run in seen.values()
            if run["status"] == "completed"
        }
        if expected <= finished and len(seen) >= len(WORKFLOWS):
            return list(seen.values()), False
        time.sleep(20)
    return list(seen.values()), True


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="command", required=True)
    run = sub.add_parser("run", help="dispatch every workflow and wait")
    run.add_argument("--ref", default=None)
    run.add_argument("--timeout", type=int, default=3600)
    sub.add_parser("status", help="list the recent runs")
    logs = sub.add_parser("logs", help="the failing log lines of a run")
    logs.add_argument("run_id", type=int)
    logs.add_argument("filter", nargs="?", default="")
    args = parser.parse_args()

    if args.command == "status":
        for item in api("/actions/runs?per_page=12").get("workflow_runs", []):
            print(f"{item['name']:10} {item['head_sha'][:8]} {item['status']:12} {item['conclusion']} {item['id']}")
        return 0

    if args.command == "logs":
        run = api(f"/actions/runs/{args.run_id}")
        print(f"run {args.run_id}: {run['name']} {run['head_sha'][:8]} -> {run['conclusion']}")
        for job in api(f"/actions/runs/{args.run_id}/jobs").get("jobs", []):
            failed_steps = [
                step
                for step in job.get("steps", [])
                if step["conclusion"] not in ("success", "skipped", None)
            ]
            if not failed_steps:
                continue
            for step in failed_steps:
                print(f"  {job['name']} step {step['number']}: {step['name']} -> {step['conclusion']}")
            text = api_bytes(f"/actions/jobs/{job['id']}/logs").decode("utf-8", "replace")
            for line in text.splitlines():
                if not args.filter or re.search(args.filter, line, re.I):
                    print("   ", line[:400])
        return 0

    ref = args.ref or subprocess.run(
        ["git", "rev-parse", "--abbrev-ref", "HEAD"], capture_output=True, text=True
    ).stdout.strip()
    # The dispatch runs the remote branch's head; this checkout may be ahead
    # of it or behind it. Match runs by the commit the dispatch will use.
    sha = resolve(ref)
    since = time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime(time.time() - 120))
    for name in WORKFLOWS:
        dispatch(name, ref)
        print(f"dispatched {name} on {ref}")
    print(f"waiting on {sha[:8]}...")
    runs, timed_out = wait(sha, since, args.timeout)
    failed = timed_out
    finished = {
        run["path"].rsplit("/", 1)[-1] for run in runs if run["status"] == "completed"
    }
    missing = [name for name, path in WORKFLOWS.items() if path not in finished]
    for item in sorted(runs, key=lambda r: r["name"]):
        status = f"{item['status']}/{item['conclusion']}"
        print(f"{item['name']:10} {item['head_sha'][:8]} {status} run={item['id']}")
        if item["status"] == "completed" and item["conclusion"] != "success":
            failed = True
            for job_name, number, step_name, conclusion in report(item):
                print(f"    {job_name} step {number}: {step_name} -> {conclusion}")
    if missing:
        # No run is not a pass: the old exit 0 on an empty observation was
        # the bug that hid every workflow for a whole batch.
        failed = True
        print(f"::error::no completed run for: {', '.join(missing)}")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
