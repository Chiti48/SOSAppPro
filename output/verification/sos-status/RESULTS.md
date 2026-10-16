# SOS status fix — 2026-10-17

- `:app:testEmulatorDebugUnitTest`: PASS, 14 tests (including 5 new SOS status regressions).
- `:app:assembleEmulatorDebug`, `:app:assembleCloudDebug`, `:app:assembleEmulatorDebugAndroidTest`: PASS.
- `:app:lintEmulatorDebug`: PASS, no errors; 37 warnings reported.
- Instrumentation on `emulator-5554` (API 33): PASS, 6 tests across `SosStatusUiTest`, `SosLayoutTest`, `SosNotificationUiTest`. See `instrumentation.txt`.
- `git diff --check`: PASS.

Cloud APK: `output/apk/SOSAppPro-sos-status-fix-cloud-debug.apk`

SHA-256: `6C96725DAACE4E8C91BFFEF7D70180B9AACA2B27358F15DDCEF543290BA61C7B`

The APK was built from the current workspace, including pre-existing chat changes. Tests installed only the emulator flavor on the emulator. No app was installed on the connected physical phone. Multi-device radio behavior has not been verified on physical devices in this change.
