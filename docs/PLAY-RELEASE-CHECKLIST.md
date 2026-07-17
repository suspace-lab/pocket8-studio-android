# Google Play release checklist

## Automated/build-ready

- Application ID: `com.pocket8.studio`; version `0.1.0` (`versionCode 1`).
- Target/compile API 36; minimum API 26.
- Play Billing 9.1.0 with non-consumable product ID `pocket8_pro`, pending purchases, restoration, and acknowledgement.
- AAB-capable Gradle release build; arm64 and x86_64 native libraries use 16 KB-compatible page alignment.
- Release build rejects known official PICO-8 runtime artifacts.
- Editor Run cold-starts current source; Stop and byte-backed Restart are emulator-verified. Runtime Lua errors return to the correct `.p8` source line.
- Per-project FAKE-08 save/state isolation and the confirmed clear-current-project action are emulator-verified; project source and snapshots are not removed by that action.
- `.p8.png` carts run directly and create editable resource-only projects for GFX/map/GFF/SFX/music; the UI discloses that original Lua cannot be recovered.
- In-app open-source notices and an unofficial-product disclaimer are bundled.
- Native Android confirmation dialogs protect destructive WebView actions such as project deletion and runtime-save clearing.
- No ads, analytics, accounts, or developer telemetry. Network permissions come from Google Play Billing dependencies.

## Requires owner/Play Console input

- Create the Play Console app for the final application ID and accept the developer distribution agreements.
- Create and activate the non-consumable one-time product `pocket8_pro`; choose regions, base price, and tax settings.
- Decide which features are Free versus Pro before enforcing entitlement gates. Current development builds do not lock creation features.
- Create and securely retain the upload keystore, configure Play App Signing, and keep credentials outside Git.
- Publish `PRIVACY-POLICY.md` at a public HTTPS URL and replace its support placeholder.
- Supply support email, website, category, pricing, countries, store descriptions, screenshots, 512×512 icon, and 1024×500 feature graphic.
- Complete Data safety (local project data; purchase handling by Google Play), content rating, ads declaration, app access, target audience, and intellectual-property declarations.
- Upload to Internal testing first. Verify a licensed tester can purchase, cancel, restore after reinstall, complete a pending purchase, and retain Pro after process/device restart.
- Run pre-launch report, physical-device matrix, accessibility scan, tablet/foldable screenshots, and a closed testing cohort before production.
