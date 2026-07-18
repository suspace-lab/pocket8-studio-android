# Handheld Player UI Upgrade and Test Report

Date: 2026-07-17

## Outcome

The native FAKE-08 player has been rebuilt around the proportions and ergonomics of a handheld console instead of translating every reference element into an independent rounded card. The real 128 × 128 game frame, native runtime, project save-state isolation and input path were preserved. A follow-up pass simplified the controls, added four speed presets and repaired full Lua-state restoration.

The portrait screen is now roughly one third larger than the first implementation and occupies the dominant part of the page. The controller deck is about one quarter shorter, uses only the controls PICO-8 needs, and shares one continuous device surface with the screen and quick actions.

![Portrait handheld player](screenshots/native-runtime.png)

![Landscape handheld player](screenshots/player-landscape.png)

## Feedback addressed

| Problem found in the first pass | Implemented correction |
| --- | --- |
| Small game area and oversized controller | Expanded the game to the maximum square allowed by the phone width; reduced the portrait deck target to 288 dp. |
| Stack of unrelated rounded cards | Screen, quick actions, deck and status now read as one continuous device; borders are limited to the screen bezel. |
| Too much purple | Replaced purple surfaces and outlines with charcoal and neutral graphite; muted lavender remains only for the run-state dot and primary face button. |
| Heavy top bar | Replaced the title capsule with a simple back/title/status/overflow app bar. |
| Five equal quick actions | Kept three direct operations—Pause, Save and Load—plus More. |
| X/Y/A/B cluster too large | Removed touch X/Y and L/R, then made A/B the same size in a compact diagonal pair. |
| Restart and mixed destinations in a permanent bottom bar | Removed the bottom navigation; Restart, screenshot, speed, help and destructive actions live in More. |
| Status looked like a data table | Removed the FPS, volume and touch-control footer entirely; transient state remains in the header. |
| Select/Start duplicated one game action | Replaced both with one clearly outlined, centered Menu button. |
| Speed was hidden in More | Added a permanent four-stop slider with 0.5×, 1×, 2× and 4× presets; 1× is the default. |
| Load flashed the saved frame, then returned to the current position | Enabled FAKE-08's Lua persistence baseline, propagated native serialization errors and restored the complete Lua sandbox atomically. |
| Large black void below the player shell | The shell now draws edge-to-edge behind the gesture navigation area, while every touch target remains above the system-bar inset. |
| Placeholder font glyphs | Quick actions now use small programmatically drawn vector icons. |
| Arbitrary radii and borders | Centralized palette and geometry tokens; screen, utility, face-button and deck radii now follow their roles. |

## UI and interaction structure

Portrait order:

1. Lightweight back, cart name, run state and overflow app bar.
2. Large square, nearest-neighbour PICO-8 display.
3. Pause, Save, Load and More quick actions.
4. Four-stop Speed slider, defaulting to 1×.
5. One-piece D-pad on the left and equal-size diagonal A/B buttons on the right.
6. One centered Menu button below the primary controls.

Landscape keeps the same `RuntimeView` alive. The largest square that fits vertically occupies the left; its four quick actions sit directly below it. The controller deck occupies the right with the Speed slider across the top and the same D-pad, A/B and Menu controls.

The More menu contains:

- Screenshot
- Restart cart
- Controls
- Clear runtime data
- Back to editor

## Implementation notes

`PlayerTheme` centralizes neutral player colors. `PlayerLayout` calculates portrait, narrow-phone and landscape geometry and owns hit testing, so drawing and functional targets cannot drift apart. `RuntimeView` only draws the computed regions and translates simultaneous pointers into the complete PICO-8 button mask. Following Android's View edge-to-edge guidance, the player background draws through the navigation-bar area, but layout calculations subtract the bottom system inset before positioning interactive controls.

Runtime mappings and operations:

- D-pad maps to PICO-8 buttons 0–3.
- B maps to the PICO-8 O button and A maps to the PICO-8 X button.
- Menu maps to the PICO-8 pause/start bit.
- Pause stops frame execution and audio playback.
- Speed offers 0.5×, 1×, 2× and 4× scheduling; altered speeds mute audio to avoid invalid playback timing.
- Save and Load use native FAKE-08 serialization, isolated by project identity and Cart-content hash. Saving now fails on an empty Lua state, and loading restores the complete Lua sandbox before execution resumes.
- Screenshot exports a 512 × 512 nearest-neighbour game frame through MediaStore.
- Restart invokes the native reset path and clears transient pause/speed state.

`NativeRuntime` serializes frame, reset, save and load access so a UI operation cannot mutate the emulator while the render thread is inside a native frame.

## Automated verification

Commands completed successfully:

```sh
npm run test:editor
./gradlew testDebugUnitTest lintDebug assembleDebug
./gradlew connectedDebugAndroidTest
```

Results:

- Editor logic tests passed for completions, document symbols, selection wrapping, diagnostics, token count and bridge parsing.
- 18 JVM tests passed in total.
- Six `PlayerLayoutTest` cases cover portrait proportions, Speed/Menu hit targets, equal A/B geometry, landscape side-by-side layout, narrow-phone ordering and navigation-inset safety.
- Three `PlayerSpeedTest` cases cover the default, all four scheduling presets and nearest-stop selection.
- Debug APK assembly passed for `arm64-v8a` and `x86_64`.
- Android Lint passed with no errors.
- One Android instrumentation smoke test passed on the Android 17 Pixel 10 emulator.

## Emulator and usability verification

Verified on the Android 17 Pixel 10 emulator:

- Entered the player from the native editor and rendered a real Cart.
- Held D-pad Right and observed the test object move from the center toward the right edge, confirming the touch-to-native input path.
- Selected 4× on the Speed slider, confirmed the thumb moved to the fourth stop and the header reported `4× speed`, then restored 1×.
- Saved with the test object on the right, moved it to the left, loaded, and confirmed several seconds later that it remained restored on the right. This exercises Lua variables rather than only the framebuffer.
- Player layout unit tests cover landscape geometry and navigation-inset clipping in addition to the portrait emulator pass.

The final pass also checked that the large game display remains square, touch controls do not cover it, A/B are equal and reachable, Menu is visibly centered, and no FPS/volume/touch-control footer remains.

## Remaining constraints

- Save/Load currently use one quick-state slot per project and Cart content; there is no named multi-slot browser.
- Screenshot captures the game frame rather than the entire handheld chrome.
- The custom player is exposed to TalkBack as one descriptive view. Per-button virtual accessibility nodes are still needed for complete TalkBack and switch-access support.
- Physical phones, tablets, Bluetooth controllers and low-refresh devices remain to be tested.
- Landscape intentionally prioritizes full screen height and wide thumb separation; an optional compact control-width setting could better suit small tablets and foldables.

## Recommended next iterations

1. Add virtual accessibility nodes with localized labels and actions for every drawn control.
2. Add optional control size, spacing and opacity calibration stored locally.
3. Add named save-state slots with thumbnails and timestamps while retaining the one-tap quick slot.
4. Detect connected gamepads and display their real names instead of generic input text.
5. Run a physical-device pass covering small phones, tablets, gesture navigation, high refresh rates and Bluetooth controllers.
