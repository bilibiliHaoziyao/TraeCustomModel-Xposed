#!/bin/bash
set -e
cd "$(dirname "$0")"
export JAVA_HOME=../tools/jdk-17.0.11+9
JAVAC=$JAVA_HOME/bin/javac
JAR=$JAVA_HOME/bin/jar
SDK=../tools/sdk
BT=$SDK/android-build-tools
PLAT=$SDK/android-34/android.jar

rm -rf build/gen build/stubclasses build/classes build/dex build/res.zip build/base.apk build/unsigned.apk build/aligned.apk
mkdir -p build/gen build/stubclasses build/classes build/dex

$BT/aapt2 compile --dir res -o build/res.zip
$BT/aapt2 link -I $PLAT --manifest AndroidManifest.xml -o build/base.apk build/res.zip \
    --java build/gen --min-sdk-version 24 --target-sdk-version 34

$JAVAC -encoding UTF-8 -source 8 -target 8 -Xlint:-options -classpath $PLAT \
    -d build/stubclasses $(find stubs -name '*.java')
$JAVAC -encoding UTF-8 -source 8 -target 8 -Xlint:-options -classpath $PLAT:build/stubclasses \
    -d build/classes $(find src -name '*.java')

$JAR cf build/stubs.jar -C build/stubclasses .
$BT/d8 --release --min-api 24 --lib $PLAT --classpath build/stubs.jar \
    --output build/dex $(find build/classes -name '*.class')

cp build/base.apk build/unsigned.apk
(cd build/dex && zip -q -j ../unsigned.apk classes.dex)
zip -q -g build/unsigned.apk assets/xposed_init
$BT/zipalign -f 4 build/unsigned.apk build/aligned.apk

# 签名口令：优先环境变量；否则读取 build/keystore.pass；首次构建随机生成。
# build/ 已在 .gitignore 中，口令不会进入仓库。
if [ -z "$TRAE_KEYSTORE_PASS" ]; then
  if [ -f build/keystore.pass ]; then
    KS_PASS="$(cat build/keystore.pass)"
  else
    KS_PASS="$(head -c 24 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 32)"
    printf '%s' "$KS_PASS" > build/keystore.pass
    chmod 600 build/keystore.pass
  fi
else
  KS_PASS="$TRAE_KEYSTORE_PASS"
fi
if [ ! -f build/trae.keystore ]; then
  $JAVA_HOME/bin/keytool -genkeypair -keystore build/trae.keystore \
    -storepass "$KS_PASS" -keypass "$KS_PASS" -alias trae \
    -keyalg RSA -keysize 2048 -validity 36500 \
    -dname "CN=TraeCustomModel,O=Muhan,C=CN"
fi
OUT=TraeCustomModel-Xposed-v2.0.0.apk
$BT/apksigner sign --ks build/trae.keystore --ks-pass pass:"$KS_PASS" \
    --key-pass pass:"$KS_PASS" --ks-key-alias trae --out "$OUT" build/aligned.apk
$BT/apksigner verify --print-certs "$OUT" | head -3
$BT/aapt dump badging "$OUT" | head -6
ls -la "$OUT"