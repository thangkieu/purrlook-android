#!/usr/bin/env bash
# Makes the new Purrlook signing key on your own computer and gives it to GitHub Actions as two secrets.
# Run it once, from a clone of this repo. Needs a JDK (for keytool), and gh signed in to set the secrets.
#
# The keystore holds two keys: "purrlook", the new one, and "purrlook-old", which signed the app before.
# The old one is still needed, because it vouches for the new one so installed apps accept the update.
set -euo pipefail
export MSYS_NO_PATHCONV=1

out="${1:-$HOME/purrlook-signing}"
old_commit=07c151aeb172e4b14a839a27378179fa565b9701
if [ -e "$out" ]; then
  echo "$out already exists. Keep it if it holds the key in use; a different key can't update the app." >&2
  exit 1
fi
command -v keytool >/dev/null || { echo "keytool is missing. Install a JDK, such as Temurin 17." >&2; exit 1; }

umask 077
mkdir -p "$out"
old="$out/old.keystore"
trap 'rm -f "$old"' EXIT
git show "$old_commit:keystore/purrlook.keystore" > "$old"
OLD_PASSWORD=$(git show "$old_commit:app/build.gradle.kts" | sed -n 's/.*storePassword = "\(.*\)".*/\1/p')
NEW_PASSWORD=$(od -An -N24 -tx1 /dev/urandom | tr -d ' \n')
export OLD_PASSWORD NEW_PASSWORD

keytool -genkeypair -keystore "$out/purrlook.keystore" -storetype PKCS12 -storepass:env NEW_PASSWORD \
  -alias purrlook -keyalg RSA -keysize 4096 -validity 20000 -dname "CN=Purrlook"
keytool -importkeystore -noprompt -srckeystore "$old" -srcstorepass:env OLD_PASSWORD -srcalias purrlook \
  -destkeystore "$out/purrlook.keystore" -deststoretype PKCS12 -deststorepass:env NEW_PASSWORD -destalias purrlook-old
printf '%s' "$NEW_PASSWORD" > "$out/password.txt"
base64 < "$out/purrlook.keystore" | tr -d '\r\n' > "$out/keystore-base64.txt"

if command -v gh >/dev/null && gh auth status >/dev/null 2>&1; then
  gh secret set PURRLOOK_KEYSTORE_BASE64 < "$out/keystore-base64.txt"
  gh secret set PURRLOOK_KEYSTORE_PASSWORD < "$out/password.txt"
  echo "The key is made and both secrets are set."
else
  echo "The key is made. gh is missing or not signed in, so add the two secrets yourself on GitHub:"
  echo "  PURRLOOK_KEYSTORE_BASE64    the text in $out/keystore-base64.txt"
  echo "  PURRLOOK_KEYSTORE_PASSWORD  the text in $out/password.txt"
fi
echo "Back up $out somewhere private. If it is lost, the app can never be updated in place again."
