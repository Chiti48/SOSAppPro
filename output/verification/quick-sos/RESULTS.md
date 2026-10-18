# Quick SOS — 0.10.4 (17)

Implemented gray idle button, three-second bottom-to-top red water fill with surrounding waves, immediate urgent SOS action, and another three-second hold to close. Early release, drag-out and backgrounding cancel the hold. Keeping a finger down after activation cannot close the newly opened request. Accessibility/keyboard activation uses explicit confirmation.

The overview saves the exact message `ขอความช่วยเหลือด่วน` through the existing SOS save/relay/outbox path. A cached fix is only initially attached if at most 30 seconds old. The subsequent GPS request requires a capture after its start and updates the same active SOS. No GPS result is fabricated; the SOS stays saved if GPS is unavailable. Closing cancels pending lookup and late location updates cannot reopen the request.

## Verified

- Cloud and emulator debug builds succeeded (`build-final.txt`).
- Lint: 0 errors, 43 warnings.
- 14/14 instrumentation tests passed (`ui-tests.txt`): five hero gesture/accessibility tests, three layout tests, three location repository/flow tests, and three actual MainActivity SOS flows.
- Actual MainActivity tested with synthetic GPS: urgent message, new coordinates after submission, cancellation by a second hold, and operation when GPS is disabled. Existing form submission also passed.
- Visually inspected idle gray, active red and partial water fill screenshots in `screenshots/`.
- Updated connected V2050 in place and verified installed version 0.10.4 / code 17. Inspected `v2050-home.png`.
- No live SOS was sent from the physical phone during verification. Delivery to real recipients was not retested for this change.

APK: `../../apk/SOSAppPro-0.10.4-quick-sos-cloud-debug.apk`

SHA-256: `40FAD477586791A7F38DA2057E2D92F502C7B04A9B874B994829C415CBFD38A2`
