# Notification verification — 17 October 2026

## Result

- JVM tests: 17 passed (copied `TEST-*.xml`).
- Android API 33 emulator: 17 SOS/chat/mesh/media tests passed in `instrumentation.txt`. The additional Cloud UI test initially failed in ActivityScenario lifecycle bookkeeping; after correcting the test's intent/lifecycle ordering it passed separately in `cloud-ui.txt` (1 test).
- Notification permission denied: 1 test passed in `permission-denied.txt`, covering both SOS and Nearby message persistence/ACK without posting notifications.
- Lint: 0 errors, 38 warnings (`lint-results.txt`).
- Debug builds succeeded for emulator, cloud, and offline. `git diff --check` passed.

The tests exercise new SOS revisions including coordinates, duplicate delivery after database reopen, closed SOS removal, message/file notifications after commit, verified attachment completion, account isolation, notification navigation/recreation, Cloud reconnect, unread state while backgrounded, and encrypted store-and-forward regression coverage.

The Cloud UI test also found a real race when creating a room while listeners were already running: the message listener started before the parent room was committed on the server. The fix waits for a confirmed server room snapshot and includes metadata changes before subscribing to messages. The test now passes for a newly created room.

Earlier attempts are retained in `initial-instrumentation.xml` and `retry-instrumentation.xml`. The initial Firebase connection failure required ADB reverse mappings for this machine's emulator-host setting; UI lifecycle tests required restoring the original launch intent before ActivityScenario transitions. These earlier failures are not counted as successful runs.

## APKs

- `../../apk/SOSAppPro-notifications-cloud-debug.apk` — includes Cloud and Nearby.
  SHA-256: `02FCA7E98F9E7BF4AF0695AD00B0714D89524B1573316CA5667E5B580C79AEB7`
- `../../apk/SOSAppPro-notifications-offline-debug.apk` — Nearby only.
  SHA-256: `0FDF188B862B4C069247984D838CBC27D60D7288C00AEE21B39AABF24A688FAB`

No production Firebase deployment or physical-phone installation was performed. Radio delivery between real phones and production Google sign-in were not tested. Cloud notifications use the running app process; this change does not add FCM wake-up after process termination. Nearby requires the nearby-network service and a delivery route.

## Final build with supplied logo

- Integrated the original supplied JPEG as the Android adaptive launcher icon and the in-app logo, preserving the source image bytes.
- Emulator, Cloud, Offline and Android test APK builds succeeded after the logo changes.
- Settings UI navigation/recreation test passed: `logo-settings-ui.txt` (1 test).
- Visually checked the Android app icon (`logo-app-info.png`), main header (`logo-home.png`) and About section (`logo-settings.png`).
- Final lint: 0 errors, 39 warnings (`logo-lint-results.txt`). `git diff --check` passed.

Use these APKs for the combined notification and logo changes:

- `../../apk/SOSAppPro-notifications-logo-cloud-debug.apk` — Cloud and Nearby.
  SHA-256: `2AC8779E20199F5F02ECD905F77C18C143C88F14F675202B86971F7323BF20DE`
- `../../apk/SOSAppPro-notifications-logo-offline-debug.apk` — Nearby only.
  SHA-256: `5F151291106E008E6DB92FEED3F53CEFEC03B2A74F0FD72FE8085E954B4087CB`
