#!/usr/bin/env bash
# Download Microsoft's ONNX Runtime iOS XCFramework (CocoaPods archive).
#
# The official host, download.onnxruntime.ai, began serving a certificate for
# another name on 2026-11-21 and answers nothing usable since; the
# microsoft/onnxruntime GitHub repository is also unreachable. The archive is
# therefore fetched from mirrors that carry Microsoft's own pod archive, and
# its sha256 is checked: two independent mirrors serving the same bytes is
# what makes the download trustworthy, and a mismatch fails the build rather
# than linking something else.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
VERSION="${ORT_IOS_VERSION:-1.24.2}"
DEST="$ROOT/ios/third_party"
FRAMEWORK="$DEST/onnxruntime.xcframework"

# Microsoft's pod archive, byte-identical on both mirrors below.
SHA256="${ORT_IOS_SHA256:-f7100a992d2a8135168c8afd831e6a58b465349101982aa58b3e11d36e600b54}"

mirrors() {
  # The official host first: if it ever recovers, it is the canonical source
  # and the same bytes satisfy the hash. The mirrors are pinned releases of
  # the same pod archive.
  echo "https://download.onnxruntime.ai/pod-archive-onnxruntime-c-$VERSION.zip"
  echo "https://github.com/palkietalkie/onnxruntime-binaries/releases/download/onnxruntime-$VERSION/pod-archive-onnxruntime-c-$VERSION.zip"
  echo "https://github.com/Ruut-Labs/onnxruntime-binaries/releases/download/onnxruntime-$VERSION/pod-archive-onnxruntime-c-$VERSION.zip"
}

# macOS ships `shasum`, not `sha256sum`; this runs on the iOS runner.
digest_of() {
  if command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$1" | cut -d' ' -f1
  else
    shasum -a 256 "$1" | cut -d' ' -f1
  fi
}

mkdir -p "$DEST"
if [ ! -d "$FRAMEWORK" ]; then
  ARCHIVE="$DEST/onnxruntime-ios-$VERSION.zip"
  OK=0
  while IFS= read -r url; do
    echo "downloading ONNX Runtime $VERSION iOS xcframework from $url"
    if ! curl -L --fail --retry 2 --max-time 600 -o "$ARCHIVE" "$url"; then
      echo "  $url did not answer" >&2
      continue
    fi
    GOT="$(digest_of "$ARCHIVE")"
    if [ "$GOT" != "$SHA256" ]; then
      echo "  $url served sha256 $GOT, not the pinned $SHA256" >&2
      rm -f "$ARCHIVE"
      continue
    fi
    OK=1
    break
  done < <(mirrors)
  if [ "$OK" != "1" ]; then
    echo "error: no mirror served the pinned ONNX Runtime $VERSION archive" >&2
    exit 1
  fi
  unzip -q "$ARCHIVE" -d "$DEST"
fi

if [ ! -d "$FRAMEWORK" ]; then
  echo "error: expected $FRAMEWORK" >&2
  exit 1
fi
echo "$FRAMEWORK"
