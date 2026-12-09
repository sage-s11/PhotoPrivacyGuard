#!/usr/bin/env bash
set -euo pipefail
input=$1
output=$2
mode=${3:-release}
TOOLS="${ANDROID_HOME:-${ANDROID_SDK_ROOT:?Android SDK missing}}/build-tools/35.0.0"
TEMP_DIR=$(mktemp -d)
trap 'rm -rf "$TEMP_DIR"' EXIT
umask 077
"$TOOLS/zipalign" -P 16 -f 4 "$input" "$TEMP_DIR/aligned.apk"
if [[ "$mode" == test ]]; then
  keytool -genkeypair -noprompt -keystore "$TEMP_DIR/test.jks" -storetype JKS -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 30 -dname 'CN=CI Smoke Test,O=PhotoPrivacyGuard,C=US'
  "$TOOLS/apksigner" sign --ks "$TEMP_DIR/test.jks" --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android --out "$output" "$TEMP_DIR/aligned.apk"
else
  : "${GUARD_KEYSTORE_BASE64:?Configure permanent release signing secrets first}"
  : "${GUARD_KEYSTORE_PASSWORD:?Missing keystore password}"
  : "${GUARD_KEY_ALIAS:?Missing key alias}"
  : "${GUARD_KEY_PASSWORD:?Missing key password}"
  printf '%s' "$GUARD_KEYSTORE_BASE64" | base64 --decode > "$TEMP_DIR/release.jks"
  "$TOOLS/apksigner" sign --ks "$TEMP_DIR/release.jks" --ks-key-alias "$GUARD_KEY_ALIAS" --ks-pass env:GUARD_KEYSTORE_PASSWORD --key-pass env:GUARD_KEY_PASSWORD --out "$output" "$TEMP_DIR/aligned.apk"
fi
"$TOOLS/apksigner" verify --verbose --print-certs "$output"
"$TOOLS/zipalign" -c -P 16 4 "$output"
