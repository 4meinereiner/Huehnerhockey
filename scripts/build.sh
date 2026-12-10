#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
: "${SDK:?Set ANDROID_HOME to the Android SDK path}"
TOOLS="$SDK/build-tools/35.0.0"
PLATFORM="$SDK/platforms/android-35/android.jar"
OUT="$PWD/build"
mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/res"
cp -R res/. "$OUT/res/"
python3 scripts/sounds.py "$OUT/res/raw"
"$TOOLS/aapt2" compile --dir "$OUT/res" -o "$OUT/resources.zip"
"$TOOLS/aapt2" link -I "$PLATFORM" --manifest AndroidManifest.xml "$OUT/resources.zip" \
  -o "$OUT/resources.apk"
javac --release 8 -encoding UTF-8 -classpath "$PLATFORM" -d "$OUT/classes" src/de/huehnerhockey/*.java
jar cf "$OUT/classes.jar" -C "$OUT/classes" .
"$TOOLS/d8" --min-api 26 --lib "$PLATFORM" --output "$OUT/dex" "$OUT/classes.jar"
(cd "$OUT/dex" && zip -q "$OUT/resources.apk" classes.dex)
"$TOOLS/zipalign" -f -p 4 "$OUT/resources.apk" "$OUT/aligned.apk"

if [[ -z "${HH_KEYSTORE:-}" ]]; then
  HH_KEYSTORE="$OUT/local-signing.p12"
  HH_KEY_ALIAS=huehnerhockey
  HH_KEY_PASS="$(python3 -c 'import secrets; print(secrets.token_hex(24))')"
  export HH_KEY_PASS
  rm -f "$HH_KEYSTORE"
  (umask 077; keytool -genkeypair -noprompt -storetype PKCS12 -keystore "$HH_KEYSTORE" \
    -storepass:env HH_KEY_PASS -alias "$HH_KEY_ALIAS" -keyalg RSA -keysize 3072 \
    -validity 10000 -dname "CN=Hühnerhockey V1" )
fi
: "${HH_KEY_ALIAS:?Set HH_KEY_ALIAS for a supplied key}"
: "${HH_KEY_PASS:?Set HH_KEY_PASS for a supplied key}"
APK="$OUT/Huehnerhockey-1.0.0.apk"
"$TOOLS/apksigner" sign --ks "$HH_KEYSTORE" --ks-key-alias "$HH_KEY_ALIAS" \
  --ks-pass env:HH_KEY_PASS --out "$APK" "$OUT/aligned.apk"
"$TOOLS/apksigner" verify --verbose --print-certs "$APK"
"$TOOLS/zipalign" -c -p 4 "$APK"
"$TOOLS/aapt2" dump badging "$APK" | grep -F "package: name='de.huehnerhockey' versionCode='1' versionName='1.0.0'"
(cd "$OUT" && sha256sum Huehnerhockey-1.0.0.apk | tee Huehnerhockey-1.0.0.apk.sha256)
