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
