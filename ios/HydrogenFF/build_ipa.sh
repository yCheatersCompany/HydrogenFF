#!/usr/bin/env bash
set -e
# Run on macOS with Xcode / Theos installed to compile Mach-O arm64 and package .ipa
make clean && make package
mkdir -p Payload/HydrogenFF.app
cp Info.plist Payload/HydrogenFF.app/Info.plist
cp .theos/obj/debug/HydrogenFF.dylib Payload/HydrogenFF.app/HydrogenFF
ldid -S Payload/HydrogenFF.app/HydrogenFF
zip -r ../../HydrogenFF-iOS.ipa Payload
rm -rf Payload
echo "Built HydrogenFF-iOS.ipa"
