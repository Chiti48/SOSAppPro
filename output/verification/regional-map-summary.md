# Regional offline map verification — 23 October 2026

- Coverage: Bangkok (TH-10) and Pathum Thani (TH-13), including Bangkok maritime boundary; rectangle 100.25,13.15 to 101.05,14.35.
- OSM data timestamp: 2026-10-20T20:23:47Z; Geofabrik country source MD5 verified.
- Generated package: 309,620,736 bytes, 44,597 raster PNG tiles, zoom 8–16.
- SQLite quick_check, every PNG, complete tile rectangle at every zoom, and both province bounding boxes: passed. See regional-map-validation.json.
- Build: Offline debug, Offline instrumentation APK, Cloud debug passed.
- JVM: 20 tests passed (unchanged tests remained up-to-date in current build).
- Android API 33 emulator: 5/5 tests passed, Wi-Fi and mobile data disabled; active default network: none. Coverage samples, invalid files, import persistence, bundled-map migration, actual raster and direct-line pixels, SOS updates and activity recreation.
- Lint: 0 errors, 47 warnings.
- A System UI ANR appeared in the first emulator screenshot after concurrent map rendering/build work; emulator restarted for additional UI verification.
- APK: output/SOSAppPro-offline-map-debug.apk (Cloud debug), 343,928,265 bytes.
- APK SHA256: FC13800F98BDC17617944DF0288DE48068C1D89EEBA75CB638CECA69D34DCB33
- No physical phone installation performed. No offline road routing; zoom above 16 enlarges saved imagery.
- After emulator restart, UI test passed again (1/1, 9 seconds). Screenshot visually verified: raster map, SOS/own markers, direct line, attribution and regional pack label; no System UI dialog. See regional-map-ui-recheck.log and regional-map-screen.png.
