#!/bin/sh
set -eu

SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
PROJECT_DIR=$(CDPATH= cd -- "$SCRIPT_DIR/../.." && pwd)
CORE_DIR="$PROJECT_DIR/third_party/fake08"
LIBRETRO_DIR="$CORE_DIR/platform/libretro"
OUTPUT="$PROJECT_DIR/app/src/main/assets/html-export/fake08-runtime.js"
export EM_CACHE="$PROJECT_DIR/build/emscripten-cache"
mkdir -p "$EM_CACHE"

if ! command -v em++ >/dev/null 2>&1; then
  echo "Emscripten is required (em++ was not found)." >&2
  exit 1
fi
if ! em++ --version | grep -q '6\.0\.1'; then
  echo "Emscripten 6.0.1 is required for reproducible HTML runtime builds." >&2
  exit 1
fi
if ! grep -q 'Independent scan-conversion implementation' "$CORE_DIR/source/graphics.cpp"; then
  echo "The commercial-safe FAKE-08 oval patch is missing. Run ./gradlew prepareFake08CommercialPatch first." >&2
  exit 1
fi
if ! grep -q "The default cart is also FAKE-08's runtime-error screen" "$CORE_DIR/source/vm.cpp"; then
  echo "The FAKE-08 runtime-error patch is missing. Run ./gradlew prepareFake08RuntimeErrorPatch first." >&2
  exit 1
fi
if ! grep -q 'void Vm::FlushCartData()' "$CORE_DIR/source/vm.cpp"; then
  echo "The HTML cartdata flush patch is missing. Run ./gradlew prepareFake08HtmlCartdataPatch first." >&2
  exit 1
fi
if ! grep -q 'Pixtridge independent implementation' "$CORE_DIR/source/filehelpers.cpp"; then
  echo "The commercial-safe helper patch is missing. Run ./gradlew prepareFake08CommercialHelpersPatch first." >&2
  exit 1
fi
if ! grep -q 'Pixtridge cart sandbox allowlist' "$CORE_DIR/source/p8GlobalLuaFunctions.h"; then
  echo "The cartridge sandbox patch is missing. Run ./gradlew prepareFake08CartSandboxPatch first." >&2
  exit 1
fi
if ! grep -q 'addr >= MemoryUpperBound' "$CORE_DIR/source/vm.cpp"; then
  echo "The cartridge memory-boundary patch is missing. Run ./gradlew prepareFake08CartSandboxPatch first." >&2
  exit 1
fi

ARCHIVE=fake08_libretro_emscripten.a
make -C "$LIBRETRO_DIR" clean platform=emscripten STATIC_LINKING=1 TARGET="$ARCHIVE" CXX="em++ -fexceptions" AR=emar
emmake make -C "$LIBRETRO_DIR" platform=emscripten STATIC_LINKING=1 TARGET="$ARCHIVE" CXX="em++ -fexceptions" AR=emar -j4

em++ "$SCRIPT_DIR/web_frontend.cpp" "$LIBRETRO_DIR/$ARCHIVE" \
  -I"$CORE_DIR/source" -I"$CORE_DIR/libs/z8lua" -I"$LIBRETRO_DIR" \
  --no-entry -Oz -flto -fexceptions -lidbfs.js \
  -sSINGLE_FILE=1 -sSINGLE_FILE_BINARY_ENCODE=0 -sALLOW_MEMORY_GROWTH=1 -sINITIAL_MEMORY=33554432 \
  -sASSERTIONS=0 -sFILESYSTEM=1 -sENVIRONMENT=web \
  -sEXPORTED_FUNCTIONS='["_malloc","_free","_web_init","_web_set_save_directory","_web_load","_web_frame","_web_reset","_web_set_buttons","_web_flush_cartdata","_web_video_ptr","_web_audio_ptr","_web_audio_count","_web_error_ptr"]' \
  -sEXPORTED_RUNTIME_METHODS='["HEAPU8","HEAPU16","HEAP16","FS","IDBFS"]' \
  -o "$OUTPUT"

make -C "$LIBRETRO_DIR" clean platform=emscripten STATIC_LINKING=1 TARGET="$ARCHIVE" CXX="em++ -fexceptions" AR=emar
find "$CORE_DIR/source" "$CORE_DIR/libs" "$LIBRETRO_DIR" -name '*.d' -type f -delete
echo "Wrote $OUTPUT"
