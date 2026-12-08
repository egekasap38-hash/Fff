#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
NCNN_TAG=20260526
MODEL_REV=2734cb1b3d4c82dc30d909ec6461f5bc3564f7b5
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
mkdir -p "$ROOT/app/src/main/cpp" "$ROOT/app/src/main/assets"
curl -fL --retry 3 "https://github.com/Tencent/ncnn/releases/download/$NCNN_TAG/ncnn-$NCNN_TAG-android-vulkan.zip" -o "$TMP/ncnn.zip"
unzip -q "$TMP/ncnn.zip" -d "$TMP"
rm -rf "$ROOT/app/src/main/cpp/ncnn"
mv "$TMP/ncnn-$NCNN_TAG-android-vulkan" "$ROOT/app/src/main/cpp/ncnn"
curl -fL --retry 3 "https://raw.githubusercontent.com/madeye/ad-skipper/$MODEL_REV/core/src/main/assets/yolo.ncnn.param" -o "$ROOT/app/src/main/assets/yolo.ncnn.param"
curl -fL --retry 3 "https://raw.githubusercontent.com/madeye/ad-skipper/$MODEL_REV/core/src/main/assets/yolo.ncnn.bin" -o "$ROOT/app/src/main/assets/yolo.ncnn.bin"
cp "$ROOT/THIRD_PARTY_LICENSES/NCNN-LICENSE.txt" "$ROOT/app/src/main/assets/NCNN-LICENSE.txt"
cp "$ROOT/THIRD_PARTY_LICENSES/MAD-EYE-MIT-LICENSE.txt" "$ROOT/app/src/main/assets/MAD-EYE-MIT-LICENSE.txt"
cp "$ROOT/THIRD_PARTY_LICENSES/VLM-BENCH-MIT-LICENSE.txt" "$ROOT/app/src/main/assets/VLM-BENCH-MIT-LICENSE.txt"
cp "$ROOT/LICENSE" "$ROOT/app/src/main/assets/GPL-3.0-LICENSE.txt"
cp "$ROOT/THIRD_PARTY_NOTICES.md" "$ROOT/app/src/main/assets/THIRD_PARTY_NOTICES.md"
test -s "$ROOT/app/src/main/assets/yolo.ncnn.param"
test -s "$ROOT/app/src/main/assets/yolo.ncnn.bin"
echo "YOLO + ncnn assets prepared. Build with: gradle assembleDebug"
