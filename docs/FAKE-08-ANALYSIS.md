# FAKE-08 source cross-check

Inspected 2026-07-11 at commit
`814991a2571ad3970e386cef48f3b148aa1c27b9` (2026-06-13).

Primary repository: <https://github.com/jtothebell/fake-08>

Relevant files:

- `source/cart.cpp:82-148`: `pxa_decompress`; the source comment credits Zepto8
  `src/pico8/code.cpp`.
- `source/cart.cpp:153-205`: `.p8.png` low-bit extraction and the `0x0000`–`0x8000`
  cart memory layout.
- `source/cart.cpp:210-276`: raw, legacy `:c:\0`, and `\0pxa` code format dispatch.
- `source/cart.cpp:329-385`: textual `.p8` section parser.
- `source/vm.cpp:346-405`: memory/audio/draw-state reset and ROM reload when loading a cart.
- `source/vm.cpp:641-664`, `772-794`: queued cart change path.
- `source/vm.cpp:1274-1351`: run/reset/load behavior.

What was adopted:

- A clean Python port of the decompression algorithm in
  `scripts/decompress_cart_code.py`.
- Format and reset behavior as hypotheses to test against official PICO-8 v0.2.7 exports.

What was not adopted or claimed:

- FAKE-08's VM functions are not interfaces to the official WebAssembly runtime.
- Its cart switching implementation does not prove that official `codo_command=9` is usable.
- Its compatibility behavior is not treated as evidence unless reproduced with official exports.

## Android integration decision

The Android application embeds the libretro core rather than the SDL host. The core already has an upstream Android `ndk-build` target, accepts in-memory `.p8` and `.p8.png` data, and exposes deterministic video, stereo audio, joypad input, reset, and serialization callbacks. The application owns those callbacks through `libpixtridge.so`; no RetroArch UI or runtime dependency ships in the APK.

Pinned inputs:

- FAKE-08: `814991a2571ad3970e386cef48f3b148aa1c27b9`
- z8lua submodule: `e6928578d46b61fd5ea30cfcf547e855a30a0553`
- Android NDK: `27.2.12479018`
- Android ABIs: `arm64-v8a`, `x86_64`

The standalone SDL route was rejected for this product because it adds a second window/input/lifecycle layer while the app already owns presentation and Android input. The libretro boundary is smaller and was validated in the Pixel emulator with native cart execution, RGB565 video, AudioTrack output, touch input, pause/resume, and direct `.p8` loading.

## Commercial oval replacement

Upstream `source/graphics.cpp` credited its `oval` and `ovalfill` implementation to a CC BY-SA 3.0 Stack Overflow answer. The Android build does not distribute that implementation. [`../patches/fake08-commercial-oval.patch`](../patches/fake08-commercial-oval.patch) replaces it with an independently written filled-ellipse scan converter and a four-neighbour boundary extractor. The implementation was derived from the implicit ellipse equation and pixel-coverage rules, not from the removed source.

Evidence:

- The patch removes the upstream URL and algorithm.
- The replacement is marked `Independent scan-conversion implementation` and is asserted by `prepareFake08CommercialPatch` before every build.
- FAKE-08's native doctest suite passes: 34 cases and 926 assertions, including the existing oval and ovalfill pixel fixtures.
- The APK build supports 16 KB pages and the Android 17 compatibility warning no longer appears.

The upstream `LICENSE.MD` still documents the removed implementation because it describes the unpatched upstream project. Android product notices distinguish the pinned upstream work from this local replacement; the removed CC BY-SA code is not a binary input.

## Commercial helper replacements

The pinned upstream also contained three small helper implementations marked with Stack Overflow URLs: hexadecimal decoding in `source/vm.cpp`, binary-file reading in `source/filehelpers.cpp`, and directory extraction in the same file. [`../patches/fake08-commercial-helpers.patch`](../patches/fake08-commercial-helpers.patch) removes those implementations and URLs and substitutes independently written bounded parsing/file helpers. The native suite covers missing and complete binary-file reads, and the build rejects any remaining `stackoverflow.com` marker in compiled FAKE-08 source, libretro source, or bundled C/C++ libraries.

## Android Cart sandbox boundary

[`../patches/fake08-cart-sandbox.patch`](../patches/fake08-cart-sandbox.patch) treats imported Cart Lua as untrusted interpreted code. The Android/HTML core:

- removes `load`, file/package libraries, directory APIs, and Fake-08 BIOS internals from the Cart environment;
- denies Cart-initiated external cartridge loading and the filename form of `reload`;
- rejects external `#include` when a Cart was supplied as in-memory bytes;
- restricts `cartdata()` keys to ASCII letters, digits, `_`, and `-`, preventing path traversal while preserving project-local saves.

Native negative tests run a Cart that verifies the blocked globals are absent, reject unsafe keys and host paths, and prove in-memory `#include` cannot read a host file. The Java host already supplies separate per-project save directories and never exposes Android APIs or a network callback to the core.

## License disposition

FAKE-08 identifies the project as MIT and incorporates components under MIT, zlib-style, LodePNG's permissive license, WTFPL 2, ISC, and public-domain terms. These allow commercial distribution when their notice conditions are retained. The generated APK includes an offline third-party notice asset. The audit does not grant rights to the PICO-8 trademark, official runtime, or third-party cartridges; those remain excluded from the Android package.
