#!/usr/bin/env bash
# Fetch the official policy set into policies/.
#
# The files are not in the repository: they are the released MicroDuck
# policies, published by Pollen/Hugging Face. The manifest is the download
# list — its `policies[].file` entries name every network in the set, so a
# policy added upstream is fetched without editing this script. The whole set
# is fetched every time, with the manifest moved into place last so a failed
# download never leaves a manifest claiming a complete set.
#
# The base URL names a ref, not necessarily a branch: point DUCK_POLICY_BASE
# at a commit or tag to pin the set.
#
# The default is pinned to a COMMIT, not `main`: the set ships new networks
# from time to time, and a duck that compiles and behaves differently on two
# runs of the same commit is a duck nobody can reproduce. `236d1835` is the
# set the local build was verified against (manifest sha256
# 5c6a73f95f388f131aaef570f6113f0d36b84a72d5755662cd57e67adf7fd24c).
#
# When the default ref is used, the manifest it serves is checked against
# that hash before anything is downloaded: a moved or rewritten ref fails
# the fetch instead of silently becoming a different policy set. Override
# with DUCK_POLICY_BASE to test a newer set deliberately.
#
# Usage: scripts/fetch-policies.sh [destination]
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DEST="${1:-$ROOT/policies}"
BASE="${DUCK_POLICY_BASE:-https://huggingface.co/pollen-robotics/microduck-policies/resolve/236d1835b03ac7b45d962efbf2fe3a6940206112}"
BASE="${BASE%/}"

# The manifest the pinned commit serves. A rewritten ref is refused rather
# than silently becoming a different policy set.
MANIFEST_SHA256="5c6a73f95f388f131aaef570f6113f0d36b84a72d5755662cd57e67adf7fd24c"

mkdir -p "$DEST"

MANIFEST_TMP="$(mktemp "$DEST/manifest.json.XXXXXX")"
trap 'rm -f "$MANIFEST_TMP"' EXIT

curl -L --fail --retry 3 -o "$MANIFEST_TMP" "$BASE/manifest.json"

# The manifest describes the whole set, so it is the one file whose identity
# is fixed here. A rewritten ref would otherwise hand the duck a policy set
# nobody verified; an explicit DUCK_POLICY_BASE skips the check on purpose.
#
# `sha256sum` is Linux-only; macOS ships `shasum`. Pick whichever exists so
# the same check runs on both runners.
digest_of() {
  if command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$1" | cut -d' ' -f1
  else
    shasum -a 256 "$1" | cut -d' ' -f1
  fi
}
if [ -z "${DUCK_POLICY_BASE:-}" ]; then
  GOT="$(digest_of "$MANIFEST_TMP")"
  if [ "$GOT" != "$MANIFEST_SHA256" ]; then
    echo "fetch-policies: manifest sha256 $GOT does not match the pinned $MANIFEST_SHA256" >&2
    exit 1
  fi
fi

# The manifest is somebody else's document, and DUCK_POLICY_BASE is
# configurable, so a `file` naming `../../etc/anything` would otherwise choose
# where the download lands. Take only plain file names — the same rule the
# official updater applies in `files_in_manifest` (updater/src/policy.rs): no
# `/`, no `\`, nothing starting with `.` (which also rejects `..`).
FILES="$(python3 - "$MANIFEST_TMP" <<'PY'
import json
import sys

path = sys.argv[1]
try:
    with open(path, encoding="utf-8") as fh:
        manifest = json.load(fh)
except (OSError, ValueError) as error:
    raise SystemExit(f"fetch-policies: cannot read {path}: {error}")

policies = manifest.get("policies")
if not isinstance(policies, list):
    raise SystemExit("fetch-policies: manifest has no policies array")

files = []
for policy in policies:
    if not isinstance(policy, dict):
        continue
    name = policy.get("file")
    if not isinstance(name, str) or not name:
        continue
    if (
        "/" in name
        or "\\" in name
        or name.startswith(".")
        or "\n" in name
        or "\r" in name
    ):
        raise SystemExit(f"fetch-policies: refusing policy file name {name!r}")
    if name not in files:
        files.append(name)

if not files:
    raise SystemExit("fetch-policies: manifest lists no policy files")

# Write LF endings even when this runs on Windows: each line is one file
# name, and a stray CR would become part of the URL.
sys.stdout.buffer.write(("\n".join(files) + "\n").encode("utf-8"))
PY
)"
while IFS= read -r f; do
  [ -n "$f" ] || continue
  if [ -s "$DEST/$f" ]; then
    continue
  fi
  # Download beside the target and rename, so a truncated transfer is never
  # mistaken for the cached file on the next run.
  curl -L --fail --retry 3 -o "$DEST/$f.part" "$BASE/$f"
  if [ ! -s "$DEST/$f.part" ]; then
    echo "fetch-policies: $f downloaded empty" >&2
    exit 1
  fi
  mv "$DEST/$f.part" "$DEST/$f"
done <<< "$FILES"

# Last, so a failed transfer above leaves no manifest claiming a complete set.
mv "$MANIFEST_TMP" "$DEST/manifest.json"
trap - EXIT

echo "official policies in $DEST:"
ls -la "$DEST"
