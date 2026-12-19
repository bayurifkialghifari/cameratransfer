# AGENTS.md

Guidance for coding agents and contributors working in this repository.

## Build and test

Windows PowerShell:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat testDebugUnitTest assembleDebug lintDebug
```

- `local.properties` is required and gitignored.
- Compile SDK and target SDK are 36; min SDK is 26; JVM target is 17.
- `testDebugUnitTest` must pass before any commit touching `codec/`.

## Architecture rules

- Keep everything under `codec/` strictly free of Android imports so it stays JVM unit-testable.
- Never add `INTERNET`, `ACCESS_NETWORK_STATE`, Bluetooth, NFC, or broad storage permissions to `AndroidManifest.xml`.
- Keep `TransferLog` in memory only. Never persist file payloads or passphrases.
- Stop CameraX cleanly in `onStop()` and never run background camera services.
- Put every user-facing string in **both** `res/values/strings.xml` and `res/values-in/strings.xml`.

## Product & visual honesty rules

- Never fabricate FPS, calibration, drop, or block-progress metrics.
- Report honest optical throughput and practical size limits.
- Single UI accent color: **Signal Vermilion** (`#D1431B` light, `#F06A3E` dark) on matte neutral zinc/carbon base.
- Check both light and dark themes.

## Git workflow rules

- Make **atomic Conventional Commits** per logical unit (`feat:`, `fix:`, `test:`, `docs:`, `chore:`).
