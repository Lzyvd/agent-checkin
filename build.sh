#!/usr/bin/env bash
# Agent Check-in —— 不依赖 Gradle 的最小构建脚本（aapt2 + javac + d8 + apksigner）
set -e

SDK="${ANDROID_HOME:-/opt/android-sdk}"
BT="$SDK/build-tools/34.0.0"
ROOT="$(cd "$(dirname "$0")" && pwd)"
cd "$ROOT"

if [ ! -f release.jks ]; then
  echo "[0/5] 生成本地签名密钥"
  keytool -genkeypair -keystore release.jks -alias agentcheckin \
    -storepass agentcheckin -keypass agentcheckin \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Agent Checkin, O=AgentCheckin, C=CN"
fi

rm -rf gen classes build
mkdir -p gen classes build/dex

echo "[1/5] aapt2 compile"
"$BT/aapt2" compile --dir res -o build/res.zip

echo "[2/5] aapt2 link"
"$BT/aapt2" link -o build/base.apk \
  -I "$SDK/platforms/android-34/android.jar" \
  --manifest AndroidManifest.xml -R build/res.zip --java gen \
  --min-sdk-version 26 --target-sdk-version 34 --auto-add-overlay \
  --version-code 12 --version-name "1.11.0"

echo "[3/5] javac"
javac -source 11 -target 11 -encoding UTF-8 \
  -classpath "$SDK/platforms/android-34/android.jar" \
  -d classes $(find src gen -name "*.java")

echo "[4/5] d8 + package"
"$BT/d8" --min-api 26 --lib "$SDK/platforms/android-34/android.jar" \
  --output build/dex $(find classes -name "*.class")
cp build/base.apk build/unsigned.apk
(cd build/dex && zip -q -X ../unsigned.apk classes.dex)
"$BT/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk

echo "[5/5] sign"
"$BT/apksigner" sign --ks release.jks --ks-key-alias agentcheckin \
  --ks-pass pass:agentcheckin --key-pass pass:agentcheckin \
  --out build/Agent-Checkin-1.11.0.apk build/aligned.apk

ls -lh build/Agent-Checkin-1.11.0.apk
