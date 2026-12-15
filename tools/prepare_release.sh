#!/usr/bin/env bash
set -euo pipefail
# Sign a CI-built APK with the existing, operator-provisioned release key.
# Never create or rotate a key implicitly. Do not publish automatically.
if [ "$#" -ne 3 ]; then echo 'Usage: prepare_release.sh INPUT.apk OUTPUT_DIR KEYSTORE' >&2; exit 2; fi
src=$1; dest=$2; key=$3
: "${ANDROID_SDK_ROOT:?Set Android SDK path}"
signer="$ANDROID_SDK_ROOT/build-tools/34.0.0/apksigner"
test -r "$key"
mkdir -p "$dest"
test ! -e "$dest/ai-adventure.apk"
"$signer" sign --ks "$key" --ks-key-alias adventure --out "$dest/ai-adventure.apk" "$src"
"$signer" verify --verbose --print-certs "$dest/ai-adventure.apk"
python3 "$(dirname "$0")/release_metadata.py" "$dest/ai-adventure.apk" "$dest/update.json"
