#!/usr/bin/env bash
# Signs an APK with the new Purrlook key, with proof from the old key so phones that have the old app accept it.
# Usage: sign-apk.sh in.apk out.apk
# With OLD_KEY_ONLY=1 it signs with the old key alone, to make an "installed app" for the update test.
# Reads PURRLOOK_KEYSTORE_FILE and PURRLOOK_KEYSTORE_PASSWORD.
set -euo pipefail
apksigner=$(ls "$ANDROID_HOME"/build-tools/*/apksigner | sort -V | tail -1)
old=(--ks "$PURRLOOK_KEYSTORE_FILE" --ks-key-alias purrlook-old --ks-pass env:PURRLOOK_KEYSTORE_PASSWORD)
new=(--ks "$PURRLOOK_KEYSTORE_FILE" --ks-key-alias purrlook --ks-pass env:PURRLOOK_KEYSTORE_PASSWORD)

if [ "${OLD_KEY_ONLY:-}" = 1 ]; then
  "$apksigner" sign "${old[@]}" --out "$2" "$1"
  exit
fi
lineage=$(mktemp -d)
trap 'rm -rf "$lineage"' EXIT
"$apksigner" rotate --out "$lineage/lineage" --old-signer "${old[@]}" --new-signer "${new[@]}"
# Android 9 (API 28), the oldest this app runs on, already accepts a changed key. apksigner's default waits for Android 13.
"$apksigner" sign "${old[@]}" --next-signer "${new[@]}" \
  --lineage "$lineage/lineage" --rotation-min-sdk-version 28 --out "$2" "$1"
