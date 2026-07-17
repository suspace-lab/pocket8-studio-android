# Android creator app implementation plan

## Status

- **Product direction:** an unofficial, local-first, PICO-8-compatible creator companion for Android.
- **Runtime direction:** replace the official web runtime with FAKE-08 in every distributable Android build.
- **Primary device:** Android phone; tablets, foldables, hardware keyboards, controllers, and styluses are enhanced layouts/input paths.
- **Commercial model under validation:** free entry tier plus a one-time Pro purchase; no advertising and no subscription in v1.
- **Current implementation state:** installable alpha with the main create/edit/run/diagnose/save/import/export loop implemented; physical-device, Play Console, signing, store-asset, compatibility-matrix, and broader device-form-factor gates remain.
- **Original planning estimate:** 11–16 weeks for one experienced developer, retained as historical planning context rather than a statement of remaining work.

This document is the execution plan for the commercial Android track. The existing web runtime work remains useful research and compatibility evidence, but official runtime assets are not part of the Android product architecture or release package.

The current FAKE-08 source and license review is maintained in [`FAKE-08-ANALYSIS.md`](FAKE-08-ANALYSIS.md). Phase 0 must refresh that review against the exact revision selected for the Android build.

## Outcome and product boundary

The product is not a general-purpose mobile IDE and is not intended to replace the complete desktop PICO-8 workflow. Its core promise is:

> Import or create a small game, make useful code and asset edits on a phone, run it immediately, save it safely offline, and move it back to a desktop workflow.

The launch experience should support this loop without a terminal, Git client, plugin system, desktop-style dock layout, or cloud account:

```text
project -> code / sprite / map edit -> run -> diagnose -> edit -> export
```

### Accepted product decisions

1. Phone UI shows one primary task at a time instead of shrinking a desktop IDE.
2. The native phone navigation remains `Code / Sprite / Map / Run`; a persistent scrollable editor strip exposes `Code / Sprite / Map / Flags / SFX / Music / Label` directly, while the project menu contains project/account actions only.
3. Projects are local-first, automatically saved, and usable without an account or network connection.
4. The Android release does not contain the official PICO-8 JS, WASM, HTML export shell, or derivatives of those assets.
5. FAKE-08 is behind an application-owned runtime interface so it can be upgraded or replaced without rewriting the editors.
6. CodeMirror 6 is the preferred WebView code-editor component. Monaco is excluded because its official mobile support contract is unsuitable.
7. Phone layouts do not use persistent split panes. A two-pane editor and live preview is a tablet enhancement, not an MVP dependency.
8. PICO-8 names and marks are used only to describe compatibility, with clear unofficial-product language.

## Existing baseline and planned reuse

The Android app is not a clean-room rewrite of the current product. Reusable candidates live in the sibling `../../web-runtime/` project and must cross the project boundary through documented source modules, generated inputs, or an explicit extraction step. The following browser-independent or local-first behavior should be retained where practical:

- `../../web-runtime/public/core/project-model.js`: project validation, merge rules, templates, and portable archive behavior.
- `../../web-runtime/public/cart-format.js` and `../../web-runtime/public/cart-source.js`: cartridge memory/resource parsing and canonical source writeback.
- `../../web-runtime/public/core/resource-workspaces.js`: semantic grouping and navigation of cartridge resources.
- `../../web-runtime/public/resource-workspace.js`: existing Sprite, Map, Flags, SFX, Music, and Label editing behavior, after mobile interaction refactoring.
- `../../web-runtime/public/compiler-client.js` and the Shrinko8 path: diagnostics/export candidate, subject to the Phase 0 runtime-input decision.
- `../../web-runtime/public/project-store.js`: behavior reference for persistence, migration, snapshots, and conflict handling; the Android implementation may use a native storage adapter.
- `../../web-runtime/public/core/runtime-core.js`: compile/run orchestration boundary, after removing assumptions specific to the official 32 KiB web-runtime loader.

The current native-textarea editor remains a browser fallback. The mobile product replaces its rendering/input layer rather than discarding project, compiler, diagnostic, and persistence behavior.

## Scope

### Required for the first closed beta

- Create, rename, duplicate, delete, import, and export local projects.
- Import `.p8` source projects.
- Export `.p8` source or a self-contained offline FAKE-08/WebAssembly HTML player without official runtime assets.
- Import `.p8.png` for running and resource editing, while clearly warning when recoverable Lua source is not available.
- Code editing with syntax highlighting, line numbers, search, go-to-line, bracket pairing, indentation, undo/redo, PICO-8 API completion, and compiler diagnostics.
- A configurable mobile quick-key row for brackets, quotes, operators, Tab, arrows, undo/redo, and Run.
- Sprite editing with the fixed palette, zoom/pan, pen, eraser, fill, selection, transforms, flags access, and transaction-based undo.
- Map editing with a bottom-sheet sprite picker, pan/zoom, draw/fill/pick tools, and clear shared-map/GFX-memory guidance.
- One-tap Run, Stop, Restart, pause/resume lifecycle handling, touch controls, hardware keyboard, and controller input.
- Autosave, crash-safe recovery, explicit snapshots, and Storage Access Framework import/export.
- Offline startup and operation after installation.
- A compatibility report tied to a pinned FAKE-08 revision.

### Required before public paid launch

- Mobile-usable Flags, SFX, and Music editing, or an explicit product statement that v1 preserves but does not edit unsupported sections.
- Runtime-accurate audio verification for representative SFX and Music fixtures.
- Save-data isolation per project/cart and clear/delete controls.
- Tablet/foldable layout, external keyboard shortcuts, mouse/stylus support, and orientation changes without data loss.
- Google Play billing, purchase restoration, privacy disclosures, open-source notices, support/export diagnostics, and release provenance checks.
- Closed-test retention and willingness-to-pay gates defined below.

### Explicit non-goals for v1

- Terminal, package manager, SSH, FTP, Git, or arbitrary filesystem workspace.
- Plugin marketplace or third-party code execution inside the editor shell.
- General Lua, JavaScript, Python, or multi-runtime project support.
- Full debugger, breakpoints, profiler, watches, or source-level runtime inspection.
- Cloud collaboration, accounts, social feed, or bundled cartridge marketplace.
- General-purpose layers, blend modes, filters, animation timeline, or Aseprite replacement.
- Exact official-runtime behavior where FAKE-08 intentionally differs and the difference cannot be resolved without proprietary code.
- Shipping community cartridges without explicit content permission.

## Mobile interaction specification

### Phone shell

```text
+--------------------------------+
| Project       status    Undo Run|
+--------------------------------+
|                                |
|       active tool, full size   |
|                                |
+--------------------------------+
|  Code   Sprite   Map    Run    |
+--------------------------------+
```

- Project management opens as a dedicated screen or modal sheet, not a permanently visible file tree.
- The top bar contains only context-relevant status and actions.
- Changing tools commits the active edit transaction before navigation.
- Returning from Run restores the previous editor, selection, zoom, cursor, and scroll position.
- All destructive actions have undo, a recovery snapshot, or a confirmation proportional to the risk.

### Code editor

- Replace the mobile textarea/input overlay with CodeMirror 6, keeping the existing project and diagnostic contracts.
- Put commonly used symbols and navigation keys in one configurable row above the soft keyboard.
- Default keys: `()`, `[]`, `{}`, quotes, comma, period, colon, `=`, `+`, `-`, Tab, arrows, comment, undo, redo, and Run.
- Support long-press alternatives instead of adding a second permanently visible row.
- Show completion for the constrained PICO-8 API and project symbols; do not add a general language server in v1.
- Make diagnostics tappable and keep the erroneous line above the soft keyboard.
- Preserve native selection, clipboard, IME composition, accessibility, and hardware-keyboard behavior.

### Sprite editor

- Canvas receives most of the screen; palette and primary tools remain reachable by the drawing hand.
- Provide left-handed and right-handed tool placement.
- Use pinch to zoom, two-finger pan, and one-finger draw. Do not overload the drawing finger with canvas navigation.
- Provide an optional offset cursor/loupe so a finger does not cover the target pixel.
- Keep the 16-color palette visible and make primary/secondary colors unambiguous.
- One continuous stroke is one undo transaction.
- Keep advanced transforms and animation preview in a collapsible sheet.

### Map editor

- Show the map full-screen and open the sprite/tile chooser from the bottom.
- Long press temporarily picks a tile; drag draws with interpolation.
- Make the shared map/GFX memory boundary visible before an edit can overwrite sprite data.
- Put sprite flags and layer filters in a secondary sheet.

### Run surface

- `Run` uses the latest committed project revision and never silently runs a stale compile.
- Runtime errors or compiler diagnostics return to the relevant source location when possible.
- Touch controls fade or hide when a hardware controller is active.
- Backgrounding pauses audio and execution; foregrounding restores the prior state or clearly restarts when restoration is unsafe.
- Phone Run is full-screen. Tablet Run may use a resizable adjacent preview after the single-pane path is stable.

## Target architecture

```text
Android app shell
  +-- project and storage service
  |     +-- app-private working copies
  |     +-- autosave and snapshots
  |     `-- Android Storage Access Framework
  +-- editor WebView
  |     +-- CodeMirror 6
  |     +-- existing project/cart modules
  |     `-- mobile Sprite/Map/Audio UI
  +-- Android bridge
  |     +-- project import/export
  |     +-- runtime lifecycle and input
  |     +-- billing and platform capabilities
  |     `-- structured errors and telemetry consent
  `-- native FAKE-08 host
        +-- cartridge loading
        +-- video surface
        +-- audio output
        +-- touch/keyboard/controller input
        `-- save-data sandbox
```

### Runtime adapter contract

The editor must depend on a narrow application-owned interface rather than FAKE-08 or libretro APIs directly:

```ts
interface RuntimeAdapter {
  loadCart(cart: Uint8Array, filename: string): Promise<void>;
  start(): Promise<void>;
  pause(): void;
  resume(): void;
  restart(): Promise<void>;
  stop(): Promise<void>;
  setButtons(player: number, mask: number): void;
  setVolume(value: number): void;
  dispose(): Promise<void>;
}
```

The native side may add internal frame, audio, save-data, and diagnostic callbacks, but those details must not leak into project or editor modules.

### FAKE-08 integration decision

Phase 0 must compare these approaches before committing the application structure:

1. **Embedded libretro core — preferred spike:** build a small Android frontend around FAKE-08's core API and own the video/audio/input callbacks.
2. **Standalone SDL/NDK host:** use FAKE-08's standalone platform path if it produces a cleaner lifecycle and input integration.
3. **WebAssembly/WebView fallback:** retain only as a contingency if native integration is blocked; it must still meet offline, audio, input, and performance gates.

The decision record must include build size, startup time, lifecycle correctness, controller behavior, save persistence, maintenance burden, and all transitive licenses.

### Cartridge input decision

Do not assume that the existing official-runtime-oriented 32 KiB payload is the long-term native runtime contract. Phase 0 must test:

- direct `.p8` loading;
- `.p8.png` loading;
- Shrinko8-generated raw/PXA payload behavior;
- includes and preprocessing;
- compressed-code limits;
- save data, multicart, audio, and input compatibility.

The chosen canonical run path must minimize transformations while preserving the source/archive model. Alternative representations may remain export formats, but the runtime adapter should have one documented input contract.

### Storage model

- Working projects live in app-private storage and are written atomically.
- Autosave occurs after a short debounce and before lifecycle suspension when possible.
- Every import and overwrite creates a bounded recovery snapshot.
- Android document URIs are treated as import/export locations, not as permanently trusted paths unless persistent permission is available and tested.
- Project identity and runtime save identity are separate; renaming a project must not silently merge another cart's save data.
- Existing project archive versions remain importable through explicit migration code.

## Delivery phases

### Phase 0 — Runtime, license, and feasibility spike (1–2 weeks)

Tasks:

- Pin a FAKE-08 revision and record its source hash, build inputs, and transitive notices.
- Replace or isolate the CC BY-SA-derived oval helper before commercial distribution; document the independent implementation and test equivalence.
- Build FAKE-08 for at least `arm64-v8a` and one emulator/development ABI.
- Prototype libretro and standalone-host paths far enough to compare lifecycle complexity.
- Run representative `.p8`, `.p8.png`, input, audio, save, map/GFX-overlap, compressed-code, and multicart fixtures.
- Decide the canonical cartridge input and runtime-host architecture.
- Add a release assertion that fails if official runtime assets or known fingerprints enter an Android package.

Exit gate:

- Code, graphics, input, audio, pause/resume, restart, and save persistence work on a physical Android device.
- No must-support fixture has an unexplained blocker.
- The runtime and dependency license inventory is acceptable for paid Google Play distribution.
- The selected integration path has a written decision record. If this gate fails, stop the native product build and reassess scope before implementing the mobile UI.

### Phase 1 — Android shell and durable projects (1–2 weeks)

Tasks:

- Create the Android application module and reproducible debug/release builds.
- Load a versioned, offline editor bundle in a hardened WebView.
- Implement the native bridge with an explicit allowlist; disable arbitrary navigation and remote script loading.
- Implement app-private project storage, atomic autosave, snapshots, import/export, and archive migrations.
- Handle process death, background/foreground transitions, orientation, low-memory restart, and WebView recreation.
- Add project-list and phone bottom-navigation shells.

Exit gate:

- A user can create or import a project, kill the app, reopen it offline, and recover the exact project and active editor state.
- No network request is required for editing an existing project.
- Import/export works with Android's document picker without broad storage permission.
- Exported HTML opens without a server or network request, renders a representative cart, and clearly discloses compatibility and save-persistence limits.

### Phase 2 — FAKE-08 runtime bridge (2–3 weeks)

Tasks:

- Implement the chosen native runtime host behind `RuntimeAdapter`.
- Connect video, audio, touch buttons, keyboard, controller, pause/resume, restart, and dispose.
- Isolate save data by project/cart identity and expose inspect/clear operations.
- Connect editor revision -> compile/serialize -> native load with stale-result rejection.
- Port the current structured lifecycle/error signals where FAKE-08 can provide equivalent evidence.
- Add compatibility and lifecycle instrumentation for test builds.

Exit gate:

- Edit -> Run -> Stop -> edit -> Run works repeatedly without process restart, stale carts, leaked audio, or lost input.
- Backgrounding silences and pauses the runtime; returning behaves consistently.
- The installable package contains no official runtime assets.

### Phase 3 — Touch-first code workflow (about 2 weeks)

Tasks:

- Integrate CodeMirror 6 and the constrained PICO-8 language support.
- Add the configurable mobile quick-key row, API completion, symbol navigation, search/replace, and diagnostics.
- Validate Gboard, Samsung Keyboard, Chinese/English IME composition, clipboard, accessibility, and hardware keyboards.
- Keep visible code above the soft keyboard during cursor movement, completion, and diagnostics.
- Preserve the existing browser textarea implementation as a fallback until regression coverage is complete.

Exit gate:

- The full create/edit/diagnose/run loop is usable on a representative 6-inch phone without a hardware keyboard.
- External-keyboard users can complete the same workflow without touch-only blockers.
- Source persistence and diagnostics pass the existing browser tests plus Android instrumentation tests.

### Phase 4 — Touch-first Sprite and Map workflow (2–3 weeks)

Tasks:

- Refactor existing resource editors around full-screen phone layouts and bottom sheets.
- Implement left/right hand placement, loupe/offset cursor, gesture separation, and transaction undo.
- Make shared Sprite/Map memory risks visible and recoverable.
- Add stylus hover/pressure only as progressive enhancement; pixel output must not depend on pressure.
- Preserve exact `.p8` section writeback and `.p8.png` payload round-trips.

Exit gate:

- A touch-only user can create a sprite, place it on the map, reference it in code, run the result, close the app, and export the unchanged source/resources.
- Continuous strokes and map drags produce one predictable undo step.
- Portrait, landscape, phone, and tablet layouts do not obscure the canvas or destructive warnings.

### Phase 5 — Flags, Audio, and creator completeness (1–2 weeks)

Tasks:

- Adapt Flags, SFX, and Music editors to the mobile shell.
- Preserve compile-free lightweight preview for editing and use FAKE-08 Run for authoritative behavior.
- Make Music -> referenced SFX navigation work without losing editor context.
- Add clear disclosure for any FAKE-08 audio behavior that differs from official PICO-8.

Exit gate:

- Representative flags, SFX, and music fixtures survive edit -> writeback -> reopen -> run.
- Audio stops reliably on navigation, pause, background, and app termination.

If this phase threatens the validation schedule, beta may preserve these sections without offering full mobile editing, but the limitation must be explicit and project round-trips must remain lossless.

### Phase 6 — Commercial beta and Google Play readiness (2–3 weeks)

Tasks:

- Measure startup, editor responsiveness, run latency, memory, battery, package size, and crash behavior on the target device matrix.
- Add one-time Pro billing and purchase restoration behind an application-owned entitlement service.
- Finalize privacy policy, support contact, content rating, data-safety declaration, screenshots, store copy, and unofficial-compatibility wording.
- Generate open-source notices and release provenance from the actual AAB inputs.
- Run internal and closed testing, compatibility regression, offline install/update, backup/restore, billing, and account-free use checks.
- Add a migration and rollback path for editor bundle, project schema, and runtime-version updates.

Exit gate:

- Release candidate passes the quality budgets and validation gates below.
- No official runtime asset, unlicensed cartridge, trademark-confusing visual, or missing third-party notice is present.
- A fresh install, update, reinstall with platform backup, and purchase restoration have documented expected behavior.

## Quality budgets and test matrix

Initial budgets are decision thresholds, not promises to the store listing. Record p50 and p95 rather than a single best run.

| Area | Initial gate |
| --- | --- |
| Warm launch to editable project | p95 <= 2 seconds on the baseline phone |
| Edit/commit to running small cart | p95 <= 750 ms after runtime initialization |
| Autosave durability | committed to durable storage within 1 second of idle |
| Drawing response | no visible dropped stroke segments at normal finger speed |
| Runtime frame pacing | stable for representative 30/60 FPS carts without editor work in the background |
| Offline behavior | create, edit, run, reopen, import, and export without application network access |
| Data integrity | zero silent project loss across kill, crash simulation, update, orientation, and low-memory recreation tests |
| Closed-beta stability | >= 99.5% crash-free users before paid public launch |

Device coverage must include:

- one lower-midrange phone with 4 GB RAM;
- one current mainstream phone;
- one Samsung device/IME path;
- one tablet or foldable;
- touch-only, hardware keyboard, Bluetooth controller, and stylus paths;
- supported Android minimum, current stable Android, and the next target-SDK migration environment.

Compatibility fixtures must cover:

- code limits and compressed code;
- PICO-8 characters and IME-safe source editing;
- Sprite/Map shared memory and flags;
- SFX and Music;
- touch, keyboard, mouse, and controllers;
- `cartdata()`/save isolation;
- `.p8`, resource-only `.p8.png`, and project archives;
- restart, repeated cart loads, background/foreground, and process recreation;
- documented multicart behavior if it is advertised.

## Market-validation gates

Do not implement the full paid feature set before observing the closed beta.

Continue from free closed beta to paid public launch only when all of these are met:

- at least 100 qualified wait-list users;
- at least 20 people install and use the beta for a real project;
- at least 10 still use it weekly in week 4;
- at least 5 explicitly accept the proposed one-time price around USD 7.99;
- no recurring compatibility blocker prevents the main edit/run/export loop;
- support burden is sustainable for one developer.

The initial monetization hypothesis is:

- **Free:** import/run, compatibility testing, and a bounded number of local projects.
- **Pro one-time purchase:** unlimited projects, advanced project management, backup/version features, and the complete creator toolset.
- **Not in v1:** ads, subscription, or paid cloud storage.

Do not finalize which export actions are paid until beta interviews confirm that the boundary feels fair and does not prevent users from trusting the product with their work.

## Risks and mitigations

| Risk | Early signal | Mitigation / decision |
| --- | --- | --- |
| FAKE-08 incompatibility | common carts fail input, audio, save, or code behavior | Phase 0 fixture gate; publish a compatibility scope; fix upstream-safe issues or stop before UI investment |
| Runtime license contamination | CC BY-SA helper or unknown transitive asset enters AAB | independent helper implementation, source inventory, automated notice/package audit |
| Official runtime accidentally ships | runtime JS/WASM copied by generic release task | separate Android asset manifest and fingerprint-based release failure |
| Desktop UI scope creep | persistent panels, tiny controls, growing settings surface | enforce one-task phone layout and v1 non-goals in review |
| Soft keyboard/IME failures | lost composition, cursor jumps, code hidden behind keyboard | CodeMirror spike plus Gboard/Samsung/Chinese IME test matrix before resource polish |
| WebView/native state divergence | editor shows revision A while runtime runs B | revision IDs, committed transactions, stale-result rejection, structured bridge acknowledgements |
| Android storage/data loss | URI permission expires or process dies mid-write | app-private atomic working copy, snapshots, SAF only at explicit import/export boundary |
| Official Android product launches | compatibility alone loses differentiation | lead with touch workflow, offline projects, interoperability, and multi-runtime-ready adapter boundary |
| Small paid market | low retention or willingness to pay | 90-day validation gates; keep scope compatible with a solo side-business budget |
| Maintenance overload | device/IME/runtime issue volume grows | narrow supported scope, automated compatibility suite, no marketplace/cloud/plugins in v1 |

## Proposed Android project shape

Create these boundaries inside `android-app/` only after Phase 0 chooses the native runtime path. The Web project remains self-contained under `../web-runtime/`:

```text
android-app/
  app/                    Android shell, lifecycle, billing, storage bridge
  runtime-fake08/         pinned native host and build integration
  runtime-api/            application-owned runtime contract
  editor-web/             CodeMirror, mobile shell, and responsive asset editors
  third_party/
    fake08/               pinned source/submodule or reproducible fetch metadata
  docs/
    IMPLEMENTATION-PLAN.md
    decisions/            runtime-host and cartridge-input ADRs
  artifacts/
    compatibility/        generated device/runtime reports
    release/              AAB provenance and notice audits

web-runtime/              independent existing Web project and its own docs/tests/artifacts
```

Do not copy generated Android outputs or upstream build caches into the repository. Record pinned revisions, patches, hashes, and reproducible commands instead.

## First implementation backlog

Execute in this order:

1. Create the FAKE-08 license/source inventory and independent oval-helper task.
2. Define the representative Android compatibility fixture list from existing samples and external carts.
3. Build the smallest physical-device FAKE-08 prototype with video, audio, input, restart, and save.
4. Write the runtime-host and canonical-cartridge-input decision records.
5. Add the Android package audit that rejects official runtime fingerprints.
6. Scaffold the Android shell, offline WebView bundle, project storage, and explicit bridge allowlist.
7. Integrate CodeMirror 6 and the quick-key row before adapting every asset editor.
8. Complete the phone Code -> Run loop and test it with real creators.
9. Adapt Sprite and Map around touch-first full-screen modes.
10. Use closed-beta evidence to decide whether Flags/Audio polish or monetization comes next.

## Definition of launch-ready

The Android creator app is launch-ready only when:

- the distributed runtime and all dependencies are legally reviewable and reproducibly pinned;
- no official runtime or unlicensed content is packaged;
- a phone-only user can complete create/import -> edit -> run -> recover -> export without a hardware keyboard or network;
- project and save data survive all lifecycle and update tests without silent loss;
- representative compatibility fixtures pass against the pinned FAKE-08 build;
- the UI is clearly unofficial and compatibility-focused;
- closed-beta retention, willingness-to-pay, stability, and support gates pass;
- the project can be maintained by the intended team size without adding deferred general-IDE features.
