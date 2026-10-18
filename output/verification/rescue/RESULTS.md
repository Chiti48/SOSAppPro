# Rescue screen verification — 2026-10-17

Version: 0.10.0 (13), Room schema 5.

- `:app:testEmulatorDebugUnitTest`: PASS, 17 tests including rescue filters/distance and previous SOS status regressions.
- `:app:assembleEmulatorDebug`, `:app:assembleCloudDebug`, `:app:assembleEmulatorDebugAndroidTest`: PASS.
- `:app:lintEmulatorDebug`: PASS, zero errors and 37 warnings.
- Android API 33 emulator: PASS, 12 tests in `RescueRepositoryTest` (4), `RescueScreenTest` (2), `SosStatusUiTest` (2), `SosLayoutTest` (3), `SosNotificationUiTest` (1). See `instrumentation.txt`.
- `git diff --check`: PASS.

Verified migration preserves SOS/queue/chat data, work logs survive database reopening, notes and stages remain account scoped, expired/closed/owned/deleted requests cannot be newly accepted, and recorded completion does not alter the sender's SOS or create an outbox entry. UI coverage includes the complete case workflow, saved notes, search/filtering, correct chat target, map button availability, large fonts, return navigation, and opening a notification while the rescue screen is open.

The first notification regression run found an ambiguous text matcher because an earlier run had retained a request with identical text. The test now selects the notified request by ID and verifies leaving the rescue screen. The final 12-test run passed.

Six screenshots under `screenshots/` were captured from the final UI and the overview and active-work detail were visually reviewed.

Cloud APK: `output/apk/SOSAppPro-0.10.0-rescue-cloud-debug.apk`

SHA-256: `DB9F49A5F621CE915905287B4267579C9FDC585B27EA53EE002C226D99F031B7`

Only the emulator was updated. No installation on the connected physical phone, multi-device radio test, or live route/navigation test was performed. Case status and notes are private local records, not shared assignments or automatic notifications to the requester.
