# Android creator app

This directory owns the planned paid Android creator companion. It is intentionally separate from the official-runtime web research project in `../web-runtime/`.

## Screenshots

<p align="center">
  <img src="docs/screenshots/code-editor.png" width="30%" alt="Pixtridge code editor in the portrait dark theme">
  <img src="docs/screenshots/problems-panel.png" width="30%" alt="Problems panel showing diagnostics above the Android keyboard">
  <img src="docs/screenshots/sprite-editor.png" width="30%" alt="Touch-first PICO-8 sprite editor and palette">
</p>

<p align="center"><sub>Code editor · diagnostics and documentation · sprite tools</sub></p>

<p align="center">
  <img src="docs/screenshots/landscape-editor.png" width="64%" alt="Responsive code editor in landscape orientation">
  <img src="docs/screenshots/native-runtime.png" width="27%" alt="Retro handheld native FAKE-08 player with touch controls">
</p>

<p align="center"><sub>Landscape editing · retro handheld native FAKE-08 playtesting</sub></p>

## Product boundary

- Unofficial and PICO-8-compatible; it must not imply Lexaloffle endorsement.
- Local-first creation workflow for code, sprites, maps, and immediate playtesting.
- FAKE-08-based distributable runtime behind an application-owned adapter.
- No official PICO-8 JS, WASM, HTML export shell, or derivative runtime assets in Android packages.
- Phone-first single-task UI, with tablet and hardware-input enhancements.

## Current status

An installable Android alpha now provides a local project store, atomic autosave and recovery snapshots, duplicate/delete/restore actions, `.p8` import/export, standalone playable `.html` export, `.p8.png` playback plus editable resource extraction, CodeMirror 6, Code/Sprite/Map/Flags/SFX/Music/Label tools, and a native FAKE-08 libretro host with video, audio, touch, keyboard/controller input, per-project saves, lifecycle state restoration, and 16 KB page-size support. The native player uses a responsive retro-handheld shell with a large square game display, tactile D-pad, compact A/B and shoulder controls, direct Pause/Save/Load actions, a secondary player menu, screenshots, measured FPS/audio status, and portrait/landscape layouts. The IDE shell is native and touch-first, with a tokenized dark theme, IME-aware CodeMirror host, QuickTools, local PICO-8 completion/diagnostics, and a native Problems panel. HTML exports are self-contained offline FAKE-08/WebAssembly players with touch and keyboard controls; they do not contain the official PICO-8 runtime. Because PNG cartridges do not preserve recoverable Lua source, PNG import creates a clearly labelled resource-only `.p8` project with a replacement Lua stub. It builds for `arm64-v8a` and `x86_64`, targets API 36, and has been exercised on the Android 17 Pixel emulator.

Play Billing 9.1.0 is integrated for the planned `pixtridge_pro` one-time product, but paid feature boundaries are intentionally not enforced until the product is configured and tested in Play Console. Release signing, public policy/support URLs, listing material, deeper compatibility coverage, and physical-device testing remain release gates.

See [`docs/IMPLEMENTATION-PLAN.md`](docs/IMPLEMENTATION-PLAN.md) for scope, architecture, phases, quality budgets, market-validation gates, risks, and launch criteria. The pinned source and license review is kept separately in [`docs/FAKE-08-ANALYSIS.md`](docs/FAKE-08-ANALYSIS.md).

The current IDE architecture, CodeMirror extensions, bridge protocol, test evidence, usability findings, limitations, and next steps are recorded in [`docs/IDE-UI-EDITOR-UPGRADE-2026-07-17.md`](docs/IDE-UI-EDITOR-UPGRADE-2026-07-17.md).

The handheld player implementation, responsive geometry, emulator evidence, usability findings, and remaining improvements are recorded in [`docs/PLAYER-UI-UPGRADE-2026-07-17.md`](docs/PLAYER-UI-UPGRADE-2026-07-17.md).

The existing Web IDE is a source of reusable project/cart behavior and compatibility fixtures, not a runtime dependency. Cross-project reuse must happen through documented modules or copied/generated release inputs rather than Android code reaching into the Web project's private build output.

## Build and run

```sh
git submodule update --init --recursive
cd android-app
node --version
npm run build:editor
npm run test:editor
./gradlew assembleDebug
./gradlew installDebug
```

The build pins NDK `27.2.12479018`. Gradle applies [`patches/fake08-commercial-oval.patch`](patches/fake08-commercial-oval.patch) when needed, replacing the upstream CC BY-SA oval implementation with the independently developed and regression-tested scan converter. It also applies the runtime-error preservation and HTML cartdata flush patches. `preBuild` rejects known official PICO-8 web-runtime filenames and pins the audited HTML runtime hash.

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`. The editor and runtime are fully packaged for offline use. Internet access is used only for Google Play Billing and an explicit, user-initiated import of a public GitHub file over HTTPS; the app has no advertising, analytics, accounts, or developer-operated network service.

The canonical privacy policy, terms, and Google Play Data safety worksheet live in [`docs/PRIVACY-POLICY.md`](docs/PRIVACY-POLICY.md), [`docs/TERMS-OF-USE.md`](docs/TERMS-OF-USE.md), and [`docs/PLAY-DATA-SAFETY.md`](docs/PLAY-DATA-SAFETY.md). The release build packages the first two documents into the app under **Privacy & terms**.

The checked-in HTML runtime can be reproduced with `sh tools/html-export/build-runtime.sh` using Emscripten. `node tools/html-export/verify-runtime.js` loads the generated WebAssembly, runs a FAKE-08 fixture, and rejects an empty frame. Android builds consume the checked-in asset and do not require Emscripten. Exported games store FAKE-08 `cartdata()` in per-project browser IndexedDB storage and fall back to session-only saves when persistent storage is unavailable. Clearing site data removes those saves; a wider browser/device matrix remains a follow-up gate.
