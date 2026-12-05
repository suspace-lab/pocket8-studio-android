# Pixtridge UI review workflow

The files in this directory are the source of truth for visual UI changes. A screenshot is evidence that the implementation matches a contract; it is not the contract itself.

## Review loop

1. Change only the relevant screen contract in `screens/` and, when necessary, the shared tokens in `ui-system.yaml`.
2. Implement the Android change.
3. Run `tools/ui-review/capture-current.sh --device <serial>`.
4. Open `build/ui-review/report/index.html` and inspect the current, reference, overlay, accessibility inventory, and contract checks.
5. After explicit approval, run the command again with `--approve` to replace the checked-in golden images.

`--approve` is intentionally explicit because it changes the visual baseline. Normal capture runs never modify reference images.

## Debug screen targets

The debug build accepts the following stable launch targets:

```sh
adb shell am start -S -n com.pixtridge.studio/.MainActivity \
  --es pixtridge.ui_review.screen sprite
```

Valid values are `projects`, `code`, `sprite`, `map`, `sfx`, `music`, and `player`. The debug-only `UiCatalogActivity` exposes the same targets as buttons.

## Contract rules

- Use exact dp values for geometry that must not be reinterpreted.
- Use shared semantic tokens instead of copying color values into screen files.
- Give every acceptance rule a stable ID.
- Record dynamic states explicitly rather than relying on whatever data happens to be on the device.
- Full-screen goldens are captured on a real emulator. Component-level tests may use host rendering later, but they do not replace device captures for the WebView editors or player.

## Icon alignment contract

- **ICON-ALIGN-001 — Pure icon controls:** An interactive control containing only an
  icon must use `IdeTheme.centeredIconView()`, which places a fixed-size `ImageView`
  inside a `FrameLayout` with `Gravity.CENTER`. Do not represent a pure icon control
  with an empty `TextView` and a compound drawable; compound drawables participate in
  font-line layout and are reserved for controls that actually contain text.
- **ICON-ALIGN-002 — Geometry:** The clickable container owns the touch target
  (normally at least 44dp). The `ImageView` owns the explicit icon size. Borders,
  dividers, badges, and sibling views must not be included in the icon's centering
  calculation.
- **ICON-ALIGN-003 — Assets:** Vector viewport whitespace must be symmetric and the
  visible path should be centered in that viewport. An optical offset is allowed only
  when geometric centering still looks wrong; document the offset beside the asset or
  component instead of hiding it in shared padding.
- **ICON-ALIGN-004 — Verification:** Instrumentation tests compare the icon center
  with its clickable container center and allow at most one physical pixel for density
  rounding. Device screenshots remain required to judge optical centering.
