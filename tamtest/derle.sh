#!/bin/bash
# Sürücü APK'sını Gradle'sız derler: derle.sh ÇIKTI.apk (ANDROID_HOME gerekir)
set -euo pipefail
cd "$(dirname "$0")"
BT=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
JAR=$(ls -d "$ANDROID_HOME"/platforms/android-3[4-6]/android.jar | sort -V | tail -1)
D=$(mktemp -d)
javac -Xlint:-options -encoding UTF-8 -source 11 -target 11 -cp "$JAR" -d "$D/sinif" $(find src -name '*.java')
"$BT/d8" --min-api 26 --lib "$JAR" --output "$D" $(find "$D/sinif" -name '*.class')
"$BT/aapt2" link -I "$JAR" --manifest AndroidManifest.xml -o "$D/a.apk"
(cd "$D" && zip -q a.apk classes.dex)
"$BT/zipalign" -f 4 "$D/a.apk" "$D/b.apk"
keytool -genkeypair -keystore "$D/k" -alias t -keyalg RSA -keysize 2048 -validity 3650 -storepass tamtest -keypass tamtest -dname CN=tamtest > /dev/null 2>&1
"$BT/apksigner" sign --ks "$D/k" --ks-pass pass:tamtest --out "$1" "$D/b.apk"
echo "sürücü: $1 ($(stat -c %s "$1") bayt)"
