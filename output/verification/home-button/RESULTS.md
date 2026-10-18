# Overview SOS button — 0.10.2 (15)

Replaced the rectangular emergency card with a circular red SOS button inspired by the supplied video. Includes subtle expanding rings, press scaling, a three-second progress arc and completion haptic feedback. Releasing early, dragging away or backgrounding cancels the hold. A completed hold opens the existing form; it does not submit a request. An existing active SOS opens on a tap. Accessibility and keyboard actions open the form directly. Animations stop while the hero is offscreen or the app is backgrounded.

## Validation

- Cloud and emulator debug APK builds passed.
- Android lint: 0 errors, 43 warnings.
- Emulator instrumentation: `SosHeroUiTest` (5) and `SosLayoutTest` (3), **8/8 passed**. See `ui-tests.txt`.
- Visually inspected overview and 2x font-scale hero screenshots.
- Installed in place on connected V2050; confirmed versionName 0.10.2 and versionCode 15.
- On V2050, a 3.3-second hold opened the empty SOS form. No SOS was submitted. Returned to overview afterward.

## Artifacts

- APK: `../../apk/SOSAppPro-0.10.2-home-button-cloud-debug.apk`
- SHA-256: `017CDDE404F8504755F7A1C8D49D5212C6B86C72915AB85D35AD7C9789C08ED4`
- Physical device: `v2050-home.png`, `v2050-form-after-hold.png`
- Emulator: `screenshots/overview.png`, `screenshots/large-text.png`
- Related layout screenshots: `layout-screenshots/`

This change preserves the previously implemented notifications, push messaging and app logo. Push delivery was not rerun for this UI-only change.
