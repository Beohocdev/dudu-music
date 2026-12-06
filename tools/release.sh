#!/bin/bash
# Publish a new version for over-the-air updates.
#   1) bump versionCode + versionName in app/build.gradle.kts
#   2) tools/release.sh "Ghi chú bản mới"
# Builds TWO APKs, both signed with the key in ../dudu-music-keys:
#   - public (NO Telegram/Gemini keys inside) -> uploaded to GitHub Releases; the head unit updates itself from it
#   - private (keys built in)                 -> apk/DuduMusic-<ver>.apk, for a fresh install by USB
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME=${JAVA_HOME:-/opt/homebrew/opt/openjdk@17}
REPO=Beohocdev/dudu-music
KEYS=../dudu-music-keys
VER=$(grep -m1 'versionName =' app/build.gradle.kts | sed 's/.*"\(.*\)".*/\1/')
NOTES=${1:-"DUDU Music $VER"}
OUT=app/build/outputs/apk/release/app-release.apk

[ -f "$KEYS/keystore.properties" ] || { echo "Thiếu $KEYS/keystore.properties (khoá ký)"; exit 1; }
if gh release view "v$VER" --repo "$REPO" >/dev/null 2>&1; then
  echo "Bản v$VER đã có trên GitHub. Tăng versionCode/versionName trước."; exit 1
fi

echo "== Build bản công khai (không khoá) v$VER"
./gradlew -q assembleRelease -PnoKeys
mkdir -p apk/public
PUB=apk/public/DuduMusic-$VER.apk
cp "$OUT" "$PUB"

# Safety net: refuse to publish if any key string is inside the public APK.
check() {   # $1 = properties file, $2 = key name
  [ -f "$1" ] || return 0
  local v; v=$(grep -m1 "^$2=" "$1" | cut -d= -f2- | tr -d ' \r')
  [ ${#v} -ge 8 ] || return 0
  if unzip -p "$PUB" 'classes*.dex' | LC_ALL=C grep -q -F "$v"; then
    echo "DỪNG: APK công khai đang chứa $2 từ $(basename "$1")"; rm -f "$PUB"; exit 1
  fi
}
check "$KEYS/telegram.properties" api_hash
check "$KEYS/gemini.properties" api_key
echo "   Không có khoá trong APK công khai."

echo "== Build bản riêng (có khoá) cho USB"
./gradlew -q assembleRelease
cp "$OUT" "apk/DuduMusic-$VER.apk"

echo "== Đăng GitHub Release v$VER"
gh release create "v$VER" "$PUB" --repo "$REPO" --title "DUDU Music $VER" --notes "$NOTES"
echo "Xong. Màn xe sẽ thấy bản $VER trong vòng 6 giờ (hoặc Cài đặt → Kiểm tra)."
