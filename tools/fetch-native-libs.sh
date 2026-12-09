#!/usr/bin/env sh
# Downloads what Carbon needs but keeps out of git: the prebuilt network cores (sing-box,
# Xray, Lantern, Aether, hev) into app/src/main/jniLibs, and the third-party emoji font and
# theme logos, which are not ours to publish in the source tree.
# Usage: sh tools/fetch-native-libs.sh [3.0.0]
set -e
VERSION="${1:-3.0.0}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
BASE="https://github.com/sinamp00/Carbon/releases/download/v$VERSION"
TMP="$(mktemp -d)"
curl -fL "$BASE/carbon-native-libs-$VERSION.zip" -o "$TMP/libs.zip"
unzip -o "$TMP/libs.zip" -d "$ROOT/app/src/main"
curl -fL "$BASE/carbon-assets-$VERSION.zip" -o "$TMP/assets.zip"
unzip -o "$TMP/assets.zip" -d "$ROOT"
echo "Done: native libraries, emoji font and theme logos are in place."
