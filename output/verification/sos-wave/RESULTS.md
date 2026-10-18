# SOS wave state — 0.10.3 (16)

- Waves animate only when an SOS is active, visible, enabled, and the app is resumed.
- No active SOS: faint static rings, reduced glow, no expanding wave or accent dot.
- Active SOS: animated wave and red accent dot; existing active-state labels remain.
- Hold-progress feedback and press response remain available before opening SOS.

Validation: Cloud/emulator APK builds passed; all 5 existing SosHeroUiTest cases passed. Inspected active and inactive screenshots. Installed in place on V2050 and confirmed version 0.10.3 (16). Two idle device screenshots taken over a second apart have identical content, confirming the inactive screen is still. No live SOS was created during verification.

APK: `../../apk/SOSAppPro-0.10.3-sos-wave-cloud-debug.apk`

SHA-256: `43B7CF18E718B9F1C3B8C9C8271519B1C2A3628E9A0DFC65233C04275CCFF066`
