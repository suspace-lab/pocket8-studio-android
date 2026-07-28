# Android implementation status

Updated: 2026-07-26

## Working end to end

| Area | Evidence |
| --- | --- |
| Native runtime | Pinned FAKE-08 libretro core runs direct `.p8` data on the Android 17 arm64 emulator; frame output displays at 128×128. |
| FAKE-08 patches | The upstream CC BY-SA oval code and three Stack Overflow-attributed helpers are replaced by independent implementations. The other pinned patches preserve runtime diagnostics, expose browser cartdata flushing, harden save-state reset, and restrict cartridge Lua to an allowlisted sandbox. All patches are reproducibly applied and verified by `preBuild`; the rebuilt native suite passes 36 cases / 941 assertions. |
| Input | Touch D-pad/O/X/pause, hardware keyboard and Android game-controller keys map to the libretro joypad; a held D-pad input moved the runtime fixture. The portrait controls now use width/remaining-height constraints, separate hit geometry, non-overlapping O/X buttons and an independently positioned pause button; the 1080×2424 emulator layout was visually verified. |
| Audio path | FAKE-08 stereo callbacks feed `AudioTrack`; perceptual speaker/headphone validation remains a physical-device gate because the CI emulator was started without host audio. |
| Lifecycle and run controls | Backgrounding pauses frame/audio work and atomically serializes FAKE-08 state. The split Run control persists either full-screen Play or Picture-in-Picture mode. PiP runs in a dedicated playback activity so the editor remains interactive; running again recompiles the current editor state and reloads the PiP session. Full-screen Run remains a cold start and cleanly releases an active PiP runtime first. Stop returns to the editor; Restart requeues the immutable in-memory cart bytes. Two consecutive emulator restarts passed after replacing FAKE-08's unsafe filename-based `retro_reset()` path. |
| Save isolation | Runtime cdata and serialized state are namespaced under the immutable project UUID; editing a cart changes the state hash, so stale VM state is not applied to changed code. About exposes a confirmed “Clear current project save data” action that recursively removes only that UUID's runtime directory; the emulator test verified the current directory disappeared while other projects and the app process remained intact. |
| Diagnostics and code editor | CodeMirror 6 is bundled offline with Lua highlighting, line numbers, search, go-to-line, bracket behavior, undo/redo, API completion, and a persisted configurable quick-key row. Code displays only the `__lua__` body; its tested projection writer merges edits into the full cart while preserving GFX/map/GFF/SFX/music/label sections. A real missing-function fixture returns from FAKE-08 to Code, reports the original Lua message and selects the correct Lua line. |
| Resource IR and editors | Public, strict Audio IR v1 and Visual IR v1 documents are the project source of truth; project format v3 migrates v1/v2 transactionally and retains the platform carrier only for unknown data and layout metadata. PICO-8 preserves the shared map/GFX projection. TIC-80 exposes all 8 banks, tile/foreground sheets, 512 flags, both video palettes, native 30-tick SFX, 8 tracks, 60 patterns and 64-row tracker editing. Whole-resource Undo/Redo and 700 ms autosave operate on immutable IR snapshots. |
| Target compilation | Typed code, visual and audio adapters validate path-aware diagnostics and deterministically compile IR into PICO-8 sections or TIC-80 chunks. Runtime Lua diagnostics map generated lines back to the original project file and line. |
| PNG cartridge import | A real upstream `.p8.png` fixture runs in FAKE-08 and produces a persisted editable resource-only project. GFX/map/GFF/SFX/music are read from FAKE-08's immutable cartridge parser output at 0x0000–0x42ff, before cartridge Lua can mutate live RAM; a pure-Java test checks nibble order, packed SFX fields, music flags and section row counts. Original Lua is explicitly reported as unrecoverable. |
| Projects | App-private atomic JSON storage, 700 ms autosave, bounded snapshots, create/open/rename/duplicate/delete/latest-restore, SAF `.p8` import/export. JavaScript confirmations and text prompts are bridged to native Android dialogs; destructive confirmations were emulator-verified. |
| HTML export | Export offers `.p8` source or a self-contained offline `.html` player. The HTML embeds the current cart, a purpose-built FAKE-08/Emscripten WebAssembly frontend, responsive touch/keyboard controls, Web Audio, unofficial-product wording and open-source notices. The core verifier initializes WASM, loads a real fixture and observes a non-empty 128×128 frame. `cartdata()/dset()/dget()` data is flushed every two seconds and stored per project in browser IndexedDB through IDBFS; unsupported/private storage falls back to the current session with an on-page warning. The sandbox-hardened runtime SHA-256 is `d866d9c01286618a4c0ec9431e5dbe168c24f299944ca5e18a24cbe445ecba43` and `preBuild` pins it. Clearing site data removes browser saves; wider browser/device compatibility coverage remains open. |
| Packaging | `arm64-v8a` and `x86_64`; target/compile API 36; 16 KB page-aligned native libraries; official-runtime filename assertion; debug APK installs on Android 17. |
| Configuration change | Portrait-to-landscape Activity recreation was exercised on the Android 17 emulator while a PNG cart was running; the selected resource project and runtime returned without a crash. Tablet/foldable and physical-device coverage remains open. |
| Billing | Google Play Billing 9.1.0 connection, `pixtridge_pro` query, purchase flow, pending-purchase support, restoration and acknowledgement compile into the app. An emulator without Play Billing fails gracefully. |
| Disclosure | In-app unofficial-product statement, third-party notices, Apache‑2.0 license, privacy policy and terms of use are bundled for offline access. A public privacy-policy URL, Play Data Safety worksheet and release checklist are maintained in `docs/`. |

## Automated commands

```sh
npm ci
npm run build:editor
npm run test:editor
node tools/html-export/verify-runtime.js
node tools/html-export/verify-runtime.js tests/fixtures/web-save.p8
javac -d /tmp/pixtridge-p8resource-test app/src/main/java/com/pixtridge/studio/P8ResourceSource.java tests/P8ResourceSourceTest.java
java -cp /tmp/pixtridge-p8resource-test com.pixtridge.studio.P8ResourceSourceTest
./gradlew assembleDebug
./gradlew testDebugUnitTest lintDebug
./gradlew bundleRelease
```

`preBuild` applies/verifies all pinned FAKE-08 patches, rejects known official PICO-8 runtime asset names, and checks that the generated offline HTML runtime is present, persistent-save capable, and hash-pinned.

The final local audit built a 16 KB-aligned debug APK and an unsigned release AAB, reported zero lint errors (seven non-blocking unused-resource, view-constructor, and localization warnings), found only `libfake08.so` and `libpixtridge.so` for each packaged ABI, and found no official-runtime filenames. The unsigned AAB is a build artifact for owner signing/internal testing, not a Play-upload-ready release.

## Open release gates

1. Test representative SFX/music through physical speakers/headphones and record underrun, background/resume, Bluetooth and focus-loss results.
2. Run the remaining native and browser compatibility fixture matrix: compressed carts, safe preprocessing, map/GFX overlap, controller variants, Safari, Firefox and Chromium mobile/desktop. Cart-initiated external includes and multicart loads are intentionally denied by the sandbox. The direct `.p8`, real `.p8.png`, restart, runtime-error, WebAssembly frame and browser-cartdata flush paths are verified; cross-browser IndexedDB persistence remains a release-matrix gate.
3. Test phone/tablet/foldable rotation, IME composition (including Chinese/Japanese keyboards), accessibility, mouse/stylus and at least two physical GPU/device families.
4. Configure `pixtridge_pro` in Play Console and test licensed, pending, cancelled, acknowledged and restored purchases. No editor features are gated yet.
5. Owner must provide the Play Console support email, pricing/free-vs-Pro boundary, upload key and store assets, and verify that the repository-backed privacy-policy URL is publicly accessible before submission.
6. Generate a signed internal-test AAB and pass Play pre-launch/closed-testing gates. A locally built unsigned release artifact is not a shippable Play release.

The implementation is therefore an installable alpha, not yet a production release candidate.
