#!/bin/bash
# Prüft eine fertige APK: gültig signiert und ohne unerwünschte Berechtigungen.
set -euo pipefail
apk=$1
sdk=${ANDROID_HOME:?ANDROID_HOME fehlt}
tools=$(find "$sdk/build-tools" -mindepth 1 -maxdepth 1 | sort -V | tail -1)

"$tools/apksigner" verify --print-certs "$apk" | grep 'SHA-256'

permissions=$("$tools/aapt2" dump permissions "$apk")
echo "$permissions"
for forbidden in INTERNET ACCESS_NETWORK_STATE RECORD_AUDIO; do
  if grep -q "android.permission.$forbidden'" <<< "$permissions"; then
    echo "Unerwünschte Berechtigung in der APK: $forbidden" >&2
    exit 1
  fi
done
