#!/usr/bin/env bash
# Fetch the Android ONNX Runtime AAR and copy its shared libraries into jniLibs.
#
# Maven Central rate-limits a shared CI address (the Android build hit 429 on
# repo1.maven.org), so the AAR is fetched from whichever mirror answers. The
# digest is checked against the sha1 Maven publishes for this exact file: a
# mirror serving something else fails the build instead of linking it.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
VERSION="${ORT_ANDROID_VERSION:-1.24.2}"
DEST="$ROOT/android/third_party"
AAR="$DEST/onnxruntime-android-$VERSION.aar"
JNILIBS="$ROOT/android/app/src/main/jniLibs"

# Maven Central publishes sha1 for artifacts (no sha256), and this is the
# value it publishes for onnxruntime-android 1.24.2.
SHA1="${ORT_ANDROID_SHA1:-345c83b483a3aa4c5d74564ce0a92c7684794c9a}"

mirrors() {
  echo "https://repo1.maven.org/maven2"
  echo "https://repo.maven.apache.org/maven2"
  echo "https://maven-central.storage-download.googleapis.com/maven2"
}

# Linux ships `sha1sum`; macOS (if this is ever run there) ships `shasum`.
digest_of() {
  if command -v sha1sum >/dev/null 2>&1; then
    sha1sum "$1" | cut -d' ' -f1
  else
    shasum -a 1 "$1" | cut -d' ' -f1
  fi
}

mkdir -p "$DEST" "$JNILIBS"
if [ ! -f "$AAR" ]; then
  PATH_IN_REPO="com/microsoft/onnxruntime/onnxruntime-android/$VERSION/onnxruntime-android-$VERSION.aar"
  OK=0
  while IFS= read -r base; do
    url="$base/$PATH_IN_REPO"
    echo "downloading ONNX Runtime $VERSION AAR from $base"
    if ! curl -L --fail --retry 3 -o "$AAR" "$url"; then
      echo "  $base did not answer" >&2
      rm -f "$AAR"
      continue
    fi
    GOT="$(digest_of "$AAR")"
    if [ "$GOT" != "$SHA1" ]; then
      echo "  $base served sha1 $GOT, not the pinned $SHA1" >&2
      rm -f "$AAR"
      continue
    fi
    OK=1
    break
  done < <(mirrors)
  if [ "$OK" != "1" ]; then
    echo "error: no mirror served the pinned ONNX Runtime $VERSION AAR" >&2
    exit 1
  fi
fi

rm -rf "$DEST/ort-android"
unzip -q "$AAR" -d "$DEST/ort-android"
for abi in arm64-v8a x86_64; do
  if [ -d "$DEST/ort-android/jni/$abi" ]; then
    mkdir -p "$JNILIBS/$abi"
    cp "$DEST"/ort-android/jni/$abi/*.so "$JNILIBS/$abi/"
  fi
done
echo "ONNX Runtime $VERSION copied into jniLibs"
