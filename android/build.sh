#!/bin/bash
set -euo pipefail
export JAVA_HOME="${JAVA_HOME:-$HOME/.local/share/mise/installs/java/temurin-21}"
SDK=${ANDROID_HOME:-$HOME/Android/Sdk}
export PATH="$JAVA_HOME/bin:$SDK/build-tools/35.0.0:$PATH"
lib="$SDK/platforms/android-35/android.jar"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
[ -f test.jks ] || keytool -genkeypair -keystore test.jks -alias demo -storepass android -keypass android -keyalg RSA -validity 90 -dname CN=PatangTest
cert=$(openssl x509 -in "${PATANG_CERT:-/tmp/patang-live/cert.pem}" -outform DER | openssl base64 -A)
test -n "$cert"
[[ ${PATANG_HOST:?Set receiver IPv4 address} =~ ^[0-9.]+$ ]]
printf 'package demo.patangphone; final class Local {static final String HOST="%s", CERT="%s";}\n' "$PATANG_HOST" "$cert" > "$out/Local.java"
for app in app; do
 d="$out/$app"
 mkdir -p "$d/classes"
 javac --release 11 -cp "$lib" -d "$d/classes" "$app"/*.java "$out/Local.java"
 d8 --min-api 30 --lib "$lib" --output "$d" "$d"/classes/demo/*/*.class
 aapt2 compile --dir "$app/res" -o "$d/res.zip"
 aapt2 link "$d/res.zip" -I "$lib" --manifest "$app/AndroidManifest.xml" -o "$d/base.apk"
 (cd "$d" && zip -q base.apk classes.dex)
 zipalign -f 4 "$d/base.apk" "$d/app.apk"
 apksigner sign --ks test.jks --ks-pass pass:android --out Patang-Live.apk "$d/app.apk"
done
