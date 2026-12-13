#!/bin/bash
# 编译「媒体播停」设置版（aapt2 + d8 + apksigner）
set -e

ROOT=$(cd "$(dirname "$0")" && pwd)
SDK=${ANDROID_SDK_ROOT:-$HOME/android-sdk}
BT=$SDK/build-tools/34.0.0
AJ=$SDK/platforms/android-34/android.jar
AAPT2=$BT/aapt2
D8=$BT/d8
ZIPALIGN=$BT/zipalign
APKSIGNER=$BT/apksigner
KS=${KEYSTORE:-$ROOT/../签名/ps.jks}

# 必须 JDK17：本机 d8 8.2.2 解析 JDK21 编出的内部类会内部报错
if ! command -v javac >/dev/null 2>&1; then
  for d in "$HOME"/tools/jdk17 "$HOME"/tools/jdk-17*; do
    if [ -x "$d/bin/javac" ]; then export PATH="$d/bin:$PATH"; break; fi
  done
fi

OUT=$ROOT/build
rm -rf "$OUT" && mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/res"

echo "== 1/5 资源"
$AAPT2 compile --dir "$ROOT/res" -o "$OUT/res/res.zip"

echo "== 2/5 javac"
javac -source 8 -target 8 -nowarn -bootclasspath "$AJ" \
      -d "$OUT/classes" $(find "$ROOT/com" -name '*.java')

echo "== 3/5 d8"
$D8 --lib "$AJ" --min-api 21 --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')

echo "== 4/5 link"
$AAPT2 link -o "$OUT/base.apk" -I "$AJ" \
    --manifest "$ROOT/AndroidManifest.xml" \
    --min-sdk-version 21 --target-sdk-version 29 \
    --version-code 23 --version-name 2.19 \
    --auto-add-overlay "$OUT/res/res.zip"

cp "$OUT/base.apk" "$OUT/withdex.apk"
(cd "$OUT/dex" && zip -q -j "$OUT/withdex.apk" classes.dex)

$ZIPALIGN -f -p 4 "$OUT/withdex.apk" "$OUT/aligned.apk"

echo "== 5/5 签名"
$APKSIGNER sign --ks "$KS" --ks-pass pass:123456 --key-pass pass:123456 \
    --ks-key-alias ps --out "$ROOT/../APK/媒体播停.apk" "$OUT/aligned.apk"

ls -l "$ROOT/../APK/媒体播停.apk"
echo "== done =="
