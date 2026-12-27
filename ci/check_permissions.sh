#!/usr/bin/env bash
# Fails if the built app asks for anything beyond the two permissions it is meant to have.
set -euo pipefail
aapt=$(ls -d "$ANDROID_HOME"/build-tools/*/aapt2 | sort -V | tail -1)
found=$("$aapt" dump permissions "$1" | sed -n "s/^uses-permission: name='\([^']*\)'.*/\1/p" | sort)
allowed="android.permission.EXPAND_STATUS_BAR
android.permission.REQUEST_DELETE_PACKAGES
com.sappa.sable.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
echo "$found"
extra=$(comm -23 <(echo "$found") <(echo "$allowed" | sort))
if [ -n "$extra" ]; then
  echo "Unexpected permissions: $extra"
  exit 1
fi
