#!/usr/bin/env bash
set -euo pipefail
# Uso: ./inject_ipa.sh FreeFire.ipa
# Requer macOS com Xcode Command Line Tools + insert_dylib

TARGET_IPA="${1:-}"
if [[ -z "$TARGET_IPA" || ! -f "$TARGET_IPA" ]]; then
  echo "Uso: ./inject_ipa.sh <caminho_do_FreeFire.ipa>"
  exit 1
fi

SDK_PATH=$(xcrun --sdk iphoneos --show-sdk-path)
clang++ -arch arm64 -isysroot "$SDK_PATH" -miphoneos-version-min=14.0 \
  -dynamiclib -fobjc-arc -std=c++17 -O2 -fvisibility=hidden \
  -install_name "@executable_path/Frameworks/HydrogenFF.dylib" \
  -framework UIKit -framework Foundation -framework QuartzCore \
  HydrogenMenu.mm -o HydrogenFF.dylib

rm -rf _tmp_ipa && mkdir -p _tmp_ipa
unzip -q "$TARGET_IPA" -d _tmp_ipa
APP_DIR=$(find _tmp_ipa/Payload -maxdepth 1 -name "*.app" | head -n 1)
BIN_NAME=$(/usr/libexec/PlistBuddy -c "Print :CFBundleExecutable" "$APP_DIR/Info.plist")

mkdir -p "$APP_DIR/Frameworks"
cp HydrogenFF.dylib "$APP_DIR/Frameworks/HydrogenFF.dylib"

if command -v insert_dylib >/dev/null 2>&1; then
  insert_dylib --inplace --all-yes "@executable_path/Frameworks/HydrogenFF.dylib" "$APP_DIR/$BIN_NAME"
else
  echo "AVISO: instale insert_dylib para injetar LC_LOAD_DYLIB no binario $BIN_NAME"
fi

codesign -f -s - "$APP_DIR/Frameworks/HydrogenFF.dylib"
(cd _tmp_ipa && zip -qr "../HydrogenFF-Injected.ipa" Payload)
rm -rf _tmp_ipa
echo "Gerado: HydrogenFF-Injected.ipa"
