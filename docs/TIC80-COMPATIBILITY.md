# TIC-80 Lua compatibility

## Runtime baseline

Pixtridge's TIC-80 target is based on the official TIC-80 source at tag
`v1.1.2837`, commit `be42d6f146cfa520b9b1050feba10cc8c14fb3bd`.
The Android build compiles the official core with its Lua 5.3, LPeg, zlib, and
blip-buf dependencies. It does not emulate TIC-80 through the PICO-8 runtime.

Initialize the pinned source with:

```sh
git submodule update --init third_party/tic80
git -C third_party/tic80 submodule update --init vendor/lua vendor/lpeg vendor/blip-buf vendor/zlib
```

## First-phase support

- Target selection at project creation: TIC-80 is listed first; PICO-8
  Compatible remains available and keeps its prior behavior.
- Lua lifecycle and API-aware code editing for `TIC`, `BOOT`, `SCN`, `BDR`,
  `OVR`, and `MENU`.
- Standard binary `.tic` import, validation, preservation of unknown chunks,
  deterministic compilation, and `.tic` export.
- Official 240×136 video, 60 Hz tick, stereo audio, gamepad input, reset, and
  error/trace forwarding through the Android player.
- Bank-preserving cartridge state for tiles, sprites, maps, flags, samples,
  waveforms, palettes, music, patterns, and unknown chunks.
- Bank 0 tile editing, sprite flags, the Sweetie16/custom bank-0 palette, and
  the complete 240×136 bank-0 map in the shared visual editors.
- Expanded project files under `src/`, `sprites/`, `maps/`, `audio/`, and
  `platform/tic80.json`. Split resources are authoritative when a project is
  reopened; the platform cartridge remains the lossless carrier for banks and
  chunks not yet exposed by an editor.

The codec follows the official four-byte chunk header and code-bank ordering.
It rejects truncated chunks, cartridges larger than 4 MiB, decompression
expansion above 512 KiB, and explicit non-Lua language cartridges. Unknown
chunk types are retained byte-for-byte during import/edit/export.

## Deliberately staged

- The visual tile editor exposes the first 256 bank-0 tiles. Other graphics
  banks and the separate foreground sprite sheet are preserved but not yet
  editable in the UI.
- TIC-80 SFX and music data are preserved and playable by the runtime, but the
  PICO-8-shaped SFX/Music editors are hidden for TIC projects until native
  TIC-80 pattern semantics are implemented.
- Keyboard, mouse, and multi-player input APIs are provided by the core, but
  the current Android overlay sends one eight-button gamepad.
- Save states and persistent-memory storage are not enabled for TIC projects
  in this phase.
- Playable HTML export remains PICO-8 Compatible only.

## Interoperability and tests

Automated coverage includes:

- codec bounds checks, multi-bank code assembly, language rejection, unknown
  chunk preservation, and deterministic compile;
- target capability isolation and PICO-8 regression tests;
- project creation, expanded-resource persistence, tile/map edits, reopen, and
  `.tic` compile equality on Android;
- an instrumentation test that loads the compiled `.tic` into the official
  embedded core, runs four frames, verifies 240×136 non-black output and audio
  bounds, and checks for a clean runtime error channel;
- an instruction-hook test proving a runaway Lua frame is interrupted without
  crashing the IDE.

The portable cartridge and desktop verification procedure live in
`test-fixtures/tic80/`.

Release validation commands:

```sh
npm run build:editor
npm run test:editor
./gradlew testDebugUnitTest assembleDebug
./gradlew connectedDebugAndroidTest
```

## Licensing and release risk

TIC-80 is MIT-licensed. Lua and LPeg are MIT-licensed; zlib uses the zlib
license. The pinned blip-buf dependency is LGPL-2.1-or-later and is currently
linked into the TIC-80 native library. Its complete license and source are
included/referenced in the app notices. Before a production store release,
obtain legal review of the chosen Android distribution and relinking/source
offer mechanism; this is a release-compliance risk, not a runtime defect.

TIC-80 compatibility does not imply endorsement by the TIC-80 project.
