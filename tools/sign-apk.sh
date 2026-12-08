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
  DEBUG_KEYSTORE="$HOME/.android/debug.keystore"

  if [ ! -f "$DEBUG_KEYSTORE" ]; then
    mkdir -p "$HOME/.android"
    (umask 077; keytool -genkeypair -noprompt       -keystore "$DEBUG_KEYSTORE" -storetype JKS       -storepass android -keypass android       -alias androiddebugkey -keyalg RSA -keysize 2048       -validity 10000 -dname "CN=Android Debug,O=Android,C=US")
  fi

  "$TOOLS/apksigner" sign --ks "$DEBUG_KEYSTORE" --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android --out "$output" "$TEMP_DIR/aligned.apk"
fi
"$TOOLS/apksigner" verify --verbose "$output"
"$TOOLS/zipalign" -c 4 "$output"
