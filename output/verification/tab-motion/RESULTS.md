# Navigation motion — 0.7.1 (12 October 2026)

Final build: `final-verification.log` — BUILD SUCCESSFUL.

- Android tests on vivo V2050 / Android 13: 5 passed, 0 failures, 0 skipped (`android-tests.xml`).
- `TabNavigationUiTest`: swipes through all five tabs in both directions, no wrap at either edge, short and vertical gestures do not select another tab, clicking then swiping uses the newly selected tab, settings suppress tab swipes.
- `UnifiedChatUiTest` / `DirectChatUiTest`: cloud and Nearby conversations keep the navigation hidden; horizontal swipes stay in the conversation; returning to the inbox restores navigation; composer actions still work.
- `UiFlowTest`: profile edits and SOS draft survive tab switches; saving and confirmation behavior still works.
- `SettingsUiTest`: preferences and returning to the previous screen still work.
- Cloud lint: 0 errors, 30 warnings (`lint-results.xml`).
- Installed with `adb install -r`, preserving existing app data. Version 0.7.1, code 9; Activity startup status `ok` (`install.log`, `installed-version.txt`, `launch.log`).

The first swipe test exposed an IME visibility flag that stayed true while its occupied height was zero. Navigation now uses the actual IME inset height. Final source contains no temporary gesture logs. Earlier debug logs are retained separately; final results are in the files named above.

Animation uses Compose AnimatedContent: directional slide, fade and 0.98-to-1 scale, approximately 260 ms. Navigation icons and bar visibility animate as well. No backend or database changes in this update.

APK: `output/apk/SOSAppPro-0.7.1-cloud-debug.apk`

SHA-256: `D46D6257E9C28E654D4868668E99BEE2A27B7EC7C7B50F13E5B2C3F33ADA56A6`
