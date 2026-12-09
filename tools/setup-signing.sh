#!/usr/bin/env bash
# Run on your own computer, never in CI. Requires GitHub CLI auth and Java keytool.
set -euo pipefail
umask 077
command -v gh >/dev/null || { echo 'Install GitHub CLI (gh) first.' >&2; exit 1; }
command -v keytool >/dev/null || { echo 'Install a JDK first.' >&2; exit 1; }
repo=${1:-sage-s11/PhotoPrivacyGuard}
gh auth status --hostname github.com
keydir="$HOME/.local/share/photoprivacyguard-signing"
key="$keydir/release.jks"
mkdir -p "$keydir"
chmod 700 "$keydir"
read -rsp 'Permanent keystore password (at least 12 characters): ' GUARD_LOCAL_PASSWORD; echo
[[ ${#GUARD_LOCAL_PASSWORD} -ge 12 ]] || { echo 'Use at least 12 characters.' >&2; exit 1; }
export GUARD_LOCAL_PASSWORD
trap 'unset GUARD_LOCAL_PASSWORD CONFIRM' EXIT
if [[ ! -f "$key" ]]; then
  read -rsp 'Confirm password: ' CONFIRM; echo
  [[ "$GUARD_LOCAL_PASSWORD" == "$CONFIRM" ]] || { echo 'Passwords differ.' >&2; exit 1; }
  keytool -genkeypair -noprompt -storetype JKS -keystore "$key" -storepass:env GUARD_LOCAL_PASSWORD -keypass:env GUARD_LOCAL_PASSWORD -alias photoprivacyguard -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=PhotoPrivacyGuard,O=PhotoPrivacyGuard'
fi
chmod 600 "$key"
keytool -list -keystore "$key" -storepass:env GUARD_LOCAL_PASSWORD -alias photoprivacyguard
printf 'Upload signing secrets for %s using the key above? [y/N] ' "$repo"; read -r answer
[[ "$answer" == y || "$answer" == Y ]] || exit 1
base64 -w0 "$key" | gh secret set GUARD_KEYSTORE_BASE64 -R "$repo"
printf '%s' "$GUARD_LOCAL_PASSWORD" | gh secret set GUARD_KEYSTORE_PASSWORD -R "$repo"
printf '%s' "$GUARD_LOCAL_PASSWORD" | gh secret set GUARD_KEY_PASSWORD -R "$repo"
printf '%s' photoprivacyguard | gh secret set GUARD_KEY_ALIAS -R "$repo"
echo "Keep an encrypted offline backup of $key and its password. Never commit or upload the key to the repository."
