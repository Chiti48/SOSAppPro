# Verification — 7 October 2026 (Asia/Bangkok)

This report records the earlier emulator-only phase. For the subsequent real Firebase setup, see [FIREBASE_CONNECTION_TH.md](FIREBASE_CONNECTION_TH.md). APK paths below refer to local build artifacts excluded from Git.

Implemented and built an Android prototype using local Firebase emulators only. No production Firebase project was created or deployed.

| Check | Result | Evidence |
|---|---|---|
| Emulator debug APK | PASS | `../apk/SOSAppPro-emulator-debug.apk` |
| Offline debug APK | PASS | `../apk/SOSAppPro-offline-debug.apk` |
| JVM protocol tests | 5 passed / 0 failures | `protocol-tests.xml` |
| Android instrumentation (API 33) | 6 passed / 0 failures / 0 skipped | `android-tests.xml` |
| Firestore Rules Emulator tests | 6 passed / 0 failures | `tests/firestore.rules.test.mjs`, run against localhost:8080 |
| Android lint emulatorDebug | PASS, warnings remain | `lint.html` |
| UI visual inspection | Home and SOS readable, no clipped controls in inspected views | `home.png`, `sos.png` |

Android instrumentation includes real Compose form interaction → Room/outbox; local database reopen; stale ACK race; immutable account binding; simulated 3-node relay, duplicate/replay and cancellation; and Firebase Emulator Auth → Room → WorkManager → Firestore server create/update/soft-delete with server-confirmed receipts.

Physical Bluetooth/Wi-Fi/Nearby radio and multi-hop operation have **not** been verified. No physical phones were attached; tests on at least 2 phones remain mandatory. Three physical phones are needed to prove the A→B→C scenario without an A→C connection. No real Google OAuth/Phone Auth/cloud deployment was tested.

Last build command:

```powershell
.\gradlew.ps1 :app:assembleEmulatorDebug :app:assembleOfflineDebug :app:testEmulatorDebugUnitTest :app:lintEmulatorDebug --console=plain
```

Earlier instrumentation command (6 tests passed):

```powershell
.\gradlew.ps1 :app:connectedEmulatorDebugAndroidTest
```

Build troubleshooting resolved: Windows Java absolute classpaths and Firestore rules paths containing Thai characters; scripts now stage build/emulator files under `%LOCALAPPDATA%/SOSAppPro`. Lint property escaping and conditional formatting errors were fixed. Remaining lint warnings concern version upgrades and API-level attributes; no lint errors remain.

APK SHA-256:

```text
SOSAppPro-emulator-debug.apk  7DCA2F9885D04827E13EF00EE920D1317001FD6EDC923871804D8FA4537BF5B6
SOSAppPro-offline-debug.apk   FF1D51A995782674F4F7B0953E770C26744BF061A5ECC393CA0F2D00E9AAADAC
```

Scope limitations and real-device test procedures: `docs/IMPLEMENTATION_TH.md`, `docs/TESTING_TH.md`, and `README.md` at the project root.
