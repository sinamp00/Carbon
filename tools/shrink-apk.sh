#!/usr/bin/env bash
# Packs an APK tighter without changing a byte of what is in it, then signs it again.
#   tools/shrink-apk.sh app/build/outputs/apk/release/app-arm64-v8a-release.apk out.apk
# It uses Zopfli (zipalign -z), which takes some minutes, so it is for releases and not for every build.
# The key is the one the build signs with: KEYSTORE, KEY_ALIAS and KEY_PASS override the debug key's.
set -euo pipefail
in=$1; out=$2
sdk=${ANDROID_HOME:-$LOCALAPPDATA/Android/Sdk}
bt=$(find "$sdk/build-tools" -maxdepth 1 -mindepth 1 -type d | sort -V | tail -1)
"$bt/zipalign" -f -z 4 "$in" "$out.tmp"
java -jar "$bt/lib/apksigner.jar" sign --ks "${KEYSTORE:-$HOME/.android/debug.keystore}" --ks-key-alias "${KEY_ALIAS:-androiddebugkey}" --ks-pass "pass:${KEY_PASS:-android}" --out "$out" "$out.tmp"
mv "$out.tmp" "$out.unsigned"
echo "$(stat -c %s "$in") -> $(stat -c %s "$out")"
