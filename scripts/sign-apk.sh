#!/usr/bin/env bash
# Signs an APK with the new Purrlook key, with proof from the old key so phones that have the old app accept it.
# Usage: sign-apk.sh in.apk out.apk
# With OLD_KEY_ONLY=1 it signs with the old key alone, to make an "installed app" for the update test.
# Reads the new key from PURRLOOK_KEYSTORE_FILE and PURRLOOK_KEYSTORE_PASSWORD. The old key comes from this repo's
# history, where it was kept until build 93. It is still needed, because it vouches for the new one.
set -euo pipefail
apksigner=$(ls "$ANDROID_HOME"/build-tools/*/apksigner | sort -V | tail -1)
old_commit=07c151aeb172e4b14a839a27378179fa565b9701
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
git cat-file -e "$old_commit" 2>/dev/null || git fetch --quiet --depth 1 origin "$old_commit"
git show "$old_commit:keystore/purrlook.keystore" > "$work/old.keystore"
OLD_PASSWORD=$(git show "$old_commit:app/build.gradle.kts" | sed -n 's/.*storePassword = "\(.*\)".*/\1/p')
export OLD_PASSWORD
old=(--ks "$work/old.keystore" --ks-key-alias purrlook --ks-pass env:OLD_PASSWORD)
new=(--ks "$PURRLOOK_KEYSTORE_FILE" --ks-key-alias purrlook --ks-pass env:PURRLOOK_KEYSTORE_PASSWORD)

if [ "${OLD_KEY_ONLY:-}" = 1 ]; then
  "$apksigner" sign "${old[@]}" --out "$2" "$1"
  exit
fi
"$apksigner" rotate --out "$work/lineage" --old-signer "${old[@]}" --new-signer "${new[@]}"
# Android 9 (API 28), the oldest this app runs on, already accepts a changed key. apksigner's default waits for Android 13.
"$apksigner" sign "${old[@]}" --next-signer "${new[@]}" \
  --lineage "$work/lineage" --rotation-min-sdk-version 28 --out "$2" "$1"
