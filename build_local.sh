#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
SDK_DIR="${CROSSLAB_SDK:-/tmp/crosslab-sdk}"
BT="$SDK_DIR/android-14"
PLAT="$SDK_DIR/android-35/android.jar"
mkdir -p build/{compiled,gen,classes,dex}
"$BT/aapt2" compile --dir app/src/main/res -o build/resources.zip
"$BT/aapt2" link -o build/base.apk -I "$PLAT" --manifest app/src/main/AndroidManifest.xml --java build/gen --auto-add-overlay build/resources.zip
java -jar "$SDK_DIR/ecj.jar" -source 8 -target 8 -proc:none -bootclasspath "$PLAT:$BT/core-lambda-stubs.jar" -d build/classes $(find app/src/main/java build/gen -name '*.java')
java -cp "$SDK_DIR/r8.jar" com.android.tools.r8.D8 --min-api 26 --lib "$PLAT" --output build/dex $(find build/classes -name '*.class')
cp build/base.apk build/unsigned.apk
(cd build/dex && zip -q -0 ../unsigned.apk classes*.dex)
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk
if [ ! -f crosslab-signing.p12 ]; then
  echo "Restore private signing backup first; never silently replace the upgrade key." >&2
  exit 1
fi
export CROSSLAB_KEYPASS="${CROSSLAB_KEYPASS:-$(cat signing_password.txt)}"
"$BT/apksigner" sign --ks crosslab-signing.p12 --ks-key-alias crosslab --ks-pass env:CROSSLAB_KEYPASS --key-pass env:CROSSLAB_KEYPASS --out build/CrossLab_Swing_Auto_V1.0_101.apk build/aligned.apk
"$BT/apksigner" verify --verbose --print-certs build/CrossLab_Swing_Auto_V1.0_101.apk
"$BT/aapt" dump badging build/CrossLab_Swing_Auto_V1.0_101.apk | head -12
