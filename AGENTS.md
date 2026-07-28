# Android emulator and ADB

- Use the official `android-cli` skill together with the `codex-android-runtime` skill for emulator, ADB, deployment, UI inspection, and device-test work.
- Keep an emulator needed across commands in a persistent foreground PTY by running the SDK emulator directly. Do not rely on `android emulator start`, `nohup`, shell backgrounding, or `&` to own that process.
- If the restricted sandbox cannot access the Android CLI bundle lock or ADB on TCP 5037, rerun the diagnostic with approved host access. Do not report the emulator as offline from a sandbox permission failure.
- Confirm readiness with host-side `adb devices -l`, an explicit serial, `adb -s <serial> get-state`, and `adb -s <serial> shell getprop sys.boot_completed`.
- Do not stop an emulator session that was not started for the current task.
