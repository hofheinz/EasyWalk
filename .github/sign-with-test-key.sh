#!/bin/bash
# Signs an APK like sign.sh, but with a key made for this run, to test the update: sign-with-test-key.sh in.apk out.apk
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
test=$(mktemp -d)
trap 'rm -rf "$test"' EXIT
keytool -genkeypair -keystore "$test/key.p12" -storetype PKCS12 -alias easywalk -keyalg RSA -keysize 2048 -validity 30 \
  -dname "CN=Test" -storepass test-pass 2> /dev/null
apksigner=$(ls -d "$ANDROID_HOME"/build-tools/*/apksigner | sort -V | tail -1)
# The same rights for the old key as in app/signing.lineage. Without the right to permissions, Android refuses the update,
# because the app declares one of its own (DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION, from androidx.core).
"$apksigner" rotate --out "$test/lineage" \
  --old-signer --ks app/preview.keystore --ks-key-alias androiddebugkey --ks-pass pass:android \
  --set-installed-data true --set-shared-uid false --set-permission true --set-rollback false --set-auth false \
  --new-signer --ks "$test/key.p12" --ks-key-alias easywalk --ks-pass pass:test-pass
SIGNING_KEY="test-pass $(base64 -w0 "$test/key.p12")" LINEAGE="$test/lineage" "$here/sign.sh" "$1" "$2"
