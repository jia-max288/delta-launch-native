#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
JAVA_HOME=${JAVA_HOME:-/usr/lib/jvm/java-17-openjdk-arm64}
export JAVA_HOME
export PATH="$JAVA_HOME/bin:$PATH"
ANDROID_JAR=/root/android/platform-tmp/android-35/android.jar
D8_JAR=/root/android/build-tools-tmp/android-15/lib/d8.jar
APKSIGNER=/usr/bin/apksigner
ZIPALIGN=/usr/bin/zipalign
AAPT2=/root/android/aapt2-arm64
rm -rf build
mkdir -p build/res build/gen build/classes build/dex dist signing
"$AAPT2" compile --dir res -o build/res.zip
"$AAPT2" link -o build/base.apk -I "$ANDROID_JAR" --manifest AndroidManifest.xml -R build/res.zip --java build/gen --auto-add-overlay -A assets
find src build/gen -name '*.java' > build/sources.txt
"$JAVA_HOME/bin/javac" -source 8 -target 8 -Xlint:-options -bootclasspath "$ANDROID_JAR" -d build/classes @build/sources.txt
find build/classes -name '*.class' > build/classes.txt
"$JAVA_HOME/bin/java" -cp "$D8_JAR" com.android.tools.r8.D8 --release --min-api 26 --lib "$ANDROID_JAR" --output build/dex @build/classes.txt
cp build/base.apk build/app-unaligned.apk
(cd build/dex && zip -q -j ../app-unaligned.apk classes.dex)
"$ZIPALIGN" -p -f 4 build/app-unaligned.apk build/app-aligned.apk
if [ ! -f signing/deltalaunch.keystore ]; then
  "$JAVA_HOME/bin/keytool" -genkeypair -v -keystore signing/deltalaunch.keystore -storetype PKCS12 \
    -alias deltalaunch -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass DeltaLaunch2026 -keypass DeltaLaunch2026 \
    -dname "CN=Delta Launch, OU=Demo, O=DSH, L=Unknown, ST=Unknown, C=CN" >/dev/null 2>&1
fi
"$APKSIGNER" sign --ks signing/deltalaunch.keystore --ks-key-alias deltalaunch \
  --ks-pass pass:DeltaLaunch2026 --key-pass pass:DeltaLaunch2026 \
  --out dist/DeltaLaunch.apk build/app-aligned.apk
"$APKSIGNER" verify --verbose dist/DeltaLaunch.apk | head -12
echo "APK: dist/DeltaLaunch.apk"
ls -l dist/DeltaLaunch.apk
