# App startup — 0.10.5 (18)

Added a centered loading screen matching the SOS control: gray circular mark, red water fill, soft surrounding waves, app name and Thai tagline. Water drawing and gray gradient are shared with the actual SOS button. The startup mark has no SOS interaction. Once initialization succeeds, fill completes over 360 ms and the UI fades into the app over 220 ms; there is no fixed artificial loading delay or claimed percentage. Animations respect lifecycle and system animation settings. Failure shows a retry action and supports large text/scrolling.

Native Android 12+ launch background and app window background now match the Compose canvas. Existing supplied app logo is retained on the system launch screen.

## Validation

- Cloud/emulator debug APK builds and Android lint passed; 0 errors, 43 warnings (`build.txt`).
- 8/8 instrumentation tests passed (`ui-tests.txt`): startup readiness and large-text retry, five SOS gesture/accessibility regressions, and actual MainActivity urgent-SOS flow with synthetic GPS.
- Inspected `screenshots/loading.png` and `screenshots/error-large-text.png`.
- Installed in place on V2050 and confirmed version 0.10.5 / code 18.
- Inspected warm launch video and cold launch frames, including water fill and transition to the home screen. Final home captured in `v2050-home.png`.
- No SOS was sent from the physical phone during this verification.

APK: `../../apk/SOSAppPro-0.10.5-startup-cloud-debug.apk`

SHA-256: `BDB6AB2B22B60016D4B50A11E5F239E284A6E4977BAFC4385C4C071E707FCB1B`
