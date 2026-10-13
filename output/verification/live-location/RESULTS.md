# Verification — SOSAppPro 0.8.0

Date: 2026-10-12. Device: vivo V2050, Android 13. Tests run in the separate emulator-flavor package with synthetic locations and Firebase demo-project accounts.

Production-package debug APK installed with `adb install -r` and launched successfully; device reports versionName 0.8.0 / versionCode 10. APK: `output/apk/SOSAppPro-0.8.0-cloud-debug.apk`. SHA-256: `100074B17DCA7588BF3BD25AE256DB6DFB870DB4564DC1A4D97538B5C1704A8A`.

- `full-verification.log`: 35 Android instrumentation tests passed; 9 JVM tests passed; cloud build and lint passed.
- `android-tests.xml`: preserved full instrumentation run before final map layout and SOS edit corrections.
- `final-validation.log` / `final-location-tests.xml`: 5 affected location tests rerun successfully on final code, covering map rendering/routing, SOS revision/edit preservation, Nearby queued updates, controller restore/stop, and service continuation with the screen off.
- `TEST-com.sosapppro.domain.*.xml`: JVM results, 9 tests, zero failures/errors.
- `lint-cloud.txt`: zero errors, 35 warnings. KTX suggestions intentionally do not replace checked synchronous preference commits.
- `live-map-route.png`: real WebView rendering, synthetic Berlin coordinates, live public walking-route response; the native GPS button is disabled because this map test supplies synthetic positions directly to the renderer.
- JavaScript syntax: `node --check app/src/main/assets/map/map.js` passed.

Rendering checks now require nonzero map dimensions, loaded map imagery, visible route instructions, and a completed WebView visual frame. Early diagnostic logs record the initial Compose test-clock and Android WebView percentage-height failures; final validation supersedes those failures.

Background test uses the Android test GPS provider, switches to Home, turns the screen off for approximately 16 seconds, injects another fix, invokes the notification Stop action, then verifies the stopped event and absence of further queued updates. It restores the GPS provider and wakes the screen in cleanup.

Not demonstrated by these tests: physical radio transfer between two phones, walking outdoors with real GPS, long-duration vendor battery restrictions, offline road routing, spoken turn-by-turn guidance. See `docs/LIVE_LOCATION_TH.md` for the field checklist and exact online/offline behavior.
