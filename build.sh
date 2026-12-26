#!/usr/bin/env bash
# Сборка APK без Gradle, только инструментами Android SDK.
# Нужно: ANDROID_HOME, build-tools 35.0.0, platforms/android-35, JDK 17+.
# Ключ: KEYSTORE (путь), KS_PASS (пароль), KEY_ALIAS (по умолчанию zamok).
set -euo pipefail
cd "$(dirname "$0")"
BT="$ANDROID_HOME/build-tools/35.0.0"
AJ="$ANDROID_HOME/platforms/android-35/android.jar"
B=build-manual
rm -rf "$B"; mkdir -p "$B"/{res,gen,classes,dex}
sed 's/<manifest /<manifest package="com.zamok.app" /' app/src/main/AndroidManifest.xml > "$B/AndroidManifest.xml"
"$BT/aapt2" compile --dir app/src/main/res -o "$B/res/res.zip"
"$BT/aapt2" link -I "$AJ" --manifest "$B/AndroidManifest.xml" --min-sdk-version 28 --target-sdk-version 35 \
  --version-code 3 --version-name 1.2 --java "$B/gen" -o "$B/base.apk" "$B/res/res.zip"
javac -nowarn --release 17 -cp "$AJ" -d "$B/classes" $(find app/src/main/java "$B/gen" -name '*.java')
"$BT/d8" --release --min-api 28 --lib "$AJ" --output "$B/dex" $(find "$B/classes" -name '*.class')
cp "$B/base.apk" "$B/unsigned.apk"; (cd "$B/dex" && zip -q -j ../unsigned.apk classes.dex)
"$BT/zipalign" -f -p 4 "$B/unsigned.apk" "$B/aligned.apk"
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass "pass:$KS_PASS" --ks-key-alias "${KEY_ALIAS:-zamok}" \
  --v4-signing-enabled false --out release/Zamok.apk "$B/aligned.apk"
echo "Готово: release/Zamok.apk"
