# Google Play release checklist

## Automated/build-ready

- Application ID: `com.pixtridge.studio`; version `0.1.0` (`versionCode 1`).
- Target/compile API 36; minimum API 26.
- Play Billing 9.1.0 with non-consumable product ID `pixtridge_pro`, pending purchases, restoration, and acknowledgement.
- AAB-capable Gradle release build; arm64 and x86_64 native libraries use 16 KB-compatible page alignment.
- Release build rejects known official PICO-8 runtime artifacts and Stack Overflow-derived source markers in compiled FAKE-08 inputs.
- Editor Run cold-starts current source; Stop and byte-backed Restart are emulator-verified. Runtime Lua errors return to the correct `.p8` source line.
- Per-project FAKE-08 save/state isolation and the confirmed clear-current-project action are emulator-verified; project source and snapshots are not removed by that action.
- `.p8.png` carts run directly and create editable resource-only projects for GFX/map/GFF/SFX/music; the UI discloses that original Lua cannot be recovered.
- In-app open-source notices, privacy policy, terms, and an unofficial-product disclaimer are bundled.
- FAKE-08 helper snippets formerly linked to Stack Overflow are replaced by independently implemented and native-tested helpers.
- The Cart sandbox blocks host `load()`, filename-based `reload()`, external `#include`, package/IO/debug libraries, BIOS internals, and unsafe `cartdata()` keys.
- Native Android confirmation dialogs protect destructive WebView actions such as project deletion and runtime-save clearing.
- No ads, analytics, accounts, or developer telemetry. Network use is limited to Google Play Billing and explicit user-initiated GitHub HTTPS import.
- The Android repository's current and committed history passes `tools/verify-public-source.sh`; no official PICO-8 runtime artifact is present.

## Requires owner/Play Console input

- Create the Play Console app for the final application ID and accept the developer distribution agreements.
- Create and activate the non-consumable one-time product `pixtridge_pro`; choose regions, base price, and tax settings.
- Decide which features are Free versus Pro before enforcing entitlement gates. Current development builds do not lock creation features.
- Create and securely retain the upload keystore, configure Play App Signing, and keep credentials outside Git.
- Confirm the GitHub-hosted privacy-policy and terms URLs are publicly accessible after the release commit is pushed.
- Supply support email, website, category, pricing, countries, store descriptions, screenshots, 512×512 icon, and 1024×500 feature graphic.
- Complete Data safety using `PLAY-DATA-SAFETY.md` (conservative ephemeral purchase-history declaration), plus content rating, ads declaration, app access, target audience, and intellectual-property declarations.
- Upload to Internal testing first. Verify a licensed tester can purchase, cancel, restore after reinstall, complete a pending purchase, and retain Pro after process/device restart.
- Run pre-launch report, physical-device matrix, accessibility scan, tablet/foldable screenshots, and a closed testing cohort before production.
