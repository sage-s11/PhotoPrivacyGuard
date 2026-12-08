#!/usr/bin/env bash
set -euo pipefail
input=$1
output=$2
TOOLS="$ANDROID_HOME/build-tools/34.0.0"
TEMP_DIR=$(mktemp -d)
trap 'rm -rf "$TEMP_DIR"' EXIT
"$TOOLS/zipalign" -f 4 "$input" "$TEMP_DIR/aligned.apk"
if [ -n "${GUARD_KEYSTORE_BASE64:-}" ]; then
  umask 077
  printf '%s' "$GUARD_KEYSTORE_BASE64" | base64 --decode > "$TEMP_DIR/release.jks"
  "$TOOLS/apksigner" sign --ks "$TEMP_DIR/release.jks" --ks-key-alias "$GUARD_KEY_ALIAS" --ks-pass env:GUARD_KEYSTORE_PASSWORD --key-pass env:GUARD_KEY_PASSWORD --out "$output" "$TEMP_DIR/aligned.apk"
else
  echo 'Using runner temporary debug key; not for stable updates or Play publishing.'
  "$TOOLS/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android --out "$output" "$TEMP_DIR/aligned.apk"
fi
"$TOOLS/apksigner" verify --verbose "$output"
"$TOOLS/zipalign" -c 4 "$output"
