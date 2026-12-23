#!/usr/bin/env bash
# Checks that an APK is signed with the new key and that the key of the installed app vouches for it.
# Usage: check-signer.sh app.apk   (reads OLD_SIGNER_SHA256 and SIGNER_SHA256)
set -euo pipefail
apksigner=$(ls "$ANDROID_HOME"/build-tools/*/apksigner | sort -V | tail -1)
signer=$("$apksigner" verify --print-certs "$1" | sed -n 's/^.*Signer.*certificate SHA-256 digest: //p' | sort -u)
history=$("$apksigner" lineage --in "$1" --print-certs | sed -n 's/^.*Signer.*certificate SHA-256 digest: //p')
echo "$1 is signed by $signer"
if [ -z "$SIGNER_SHA256" ] || [ "$signer" != "$SIGNER_SHA256" ]; then
  echo "This is not the pinned Purrlook key (${SIGNER_SHA256:-none pinned yet})"
  exit 1
fi
if [ "$(head -1 <<< "$history")" != "$OLD_SIGNER_SHA256" ]; then
  echo "The key of the installed app does not vouch for it"
  exit 1
fi
