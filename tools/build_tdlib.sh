#!/usr/bin/env bash
# Builds TDLib (Telegram library) for arm64 Android from the official source and copies it into the app.
# Needs: JDK 17 (brew openjdk@17), php (brew php), Xcode command line tools. Takes ~30-60 min the first time.
# The build folder must have NO spaces in its path (Android tools break), so it lives in ~/tdlib-build.
set -euo pipefail
APP="$(cd "$(dirname "$0")/.." && pwd)"
B="$HOME/tdlib-build"
export JAVA_HOME=/opt/homebrew/opt/openjdk@17
export PATH="$JAVA_HOME/bin:$PATH"
mkdir -p "$B"
[ -d "$B/td" ] || git clone --depth 1 https://github.com/tdlib/td.git "$B/td"
cd "$B/td/example/android"
[ -d SDK ] || ./fetch-sdk.sh
[ -d third-party/openssl ] || ./build-openssl.sh
./build-tdlib.sh '' '' '' '' 'Java' 29 'arm64-v8a'
mkdir -p "$APP/app/src/main/jniLibs/arm64-v8a" "$APP/app/src/main/java/org/drinkless/tdlib"
cp tdlib/libs/arm64-v8a/libtdjni.so "$APP/app/src/main/jniLibs/arm64-v8a/"
cp tdlib/java/org/drinkless/tdlib/*.java "$APP/app/src/main/java/org/drinkless/tdlib/"
echo "TDLib $(grep -m1 'TDLib VERSION' "$B/td/CMakeLists.txt") copied into the app."
