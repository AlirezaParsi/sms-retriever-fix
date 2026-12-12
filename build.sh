#!/data/data/com.termux/files/usr/bin/bash
set -eo pipefail
cd "$(dirname "$0")"
J=$HOME/android-sdk/platforms/android-36/android.jar
rm -rf build && mkdir -p build/classes
aapt2 link -I "$J" --manifest app/AndroidManifest.xml -o build/base.apk
javac -source 8 -target 8 -bootclasspath "$J" -d build/classes $(find src -name "*.java") -nowarn
d8 --min-api 26 --lib "$J" --output build $(find build/classes -name "*.class")
(cd build && cp base.apk unaligned.apk && zip -q unaligned.apk classes.dex)
zipalign -f 4 build/unaligned.apk build/aligned.apk
apksigner sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --key-pass pass:android \
  --out build/smsretrieverfix.apk build/aligned.apk
cp build/classes.dex module/smsfix.dex
ls -l build/smsretrieverfix.apk
