#!/usr/bin/env bash
# APK eksperimen versi rilis (R8, lebih ringan dari build debug), ditandatangani kunci debug lokal yang sama
# dengan APK eksperimen sebelumnya. Kunci rilis resmi tidak dipakai dan tidak dibutuhkan.
set -euo pipefail
cd "$(dirname "$0")/../.."
tmp=$(mktemp -d)
cp debug.keystore "$tmp/exp.jks"
keytool -changealias -keystore "$tmp/exp.jks" -storepass android -keypass android -alias androiddebugkey -destalias upload
KEYSTORE_PATH="$tmp/exp.jks" STORE_PASSWORD=android KEY_PASSWORD=android \
  gradle --console=plain -q --init-script tools/experimental/experimental.init.gradle \
  -PexperimentalSha="$(git rev-parse --short HEAD)" :app:assembleRelease
rm -rf "$tmp"
echo "app/build/outputs/apk/release/app-release.apk"
