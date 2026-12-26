#!/bin/bash
# Signs an APK with the private key: .github/sign.sh in.apk out.apk
#
# SIGNING_KEY holds the password, a space, and the key store in base64. The first versions were signed with the public key
# in app/preview.keystore. The lineage is signed with both keys. It proves to Android 9 and newer that the new key takes
# over, so the app can be updated and keeps its walks. Android 8 does not know lineages and goes on using the public key.
set -euo pipefail
umask 077
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
read -r password key <<< "$(tr -s '[:space:]' ' ' <<< "$SIGNING_KEY")"
export PRIVATE_PASS=$password PUBLIC_PASS=android
base64 -d <<< "$key" > "$work/key.p12"
unset SIGNING_KEY password key
apksigner=$(ls -d "$ANDROID_HOME"/build-tools/*/apksigner | sort -V | tail -1)
"$apksigner" sign --out "$2" --lineage "${LINEAGE:-app/signing.lineage}" --rotation-min-sdk-version 28 --v4-signing-enabled false \
  --ks app/preview.keystore --ks-key-alias androiddebugkey --ks-pass env:PUBLIC_PASS \
  --next-signer --ks "$work/key.p12" --ks-key-alias easywalk --ks-pass env:PRIVATE_PASS "$1"
"$apksigner" verify --min-sdk-version 28 --print-certs "$2" | grep 'certificate DN'
chmod 644 "$2"
