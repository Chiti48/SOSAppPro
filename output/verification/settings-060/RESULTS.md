# UX/settings 0.6.0 — verification

Date: 2026-10-08 (Asia/Bangkok)
Device: vivo V2050, Android 13

- `final.txt`: build successful; 5 instrumentation tests passed, 0 failed/skipped. Includes settings preference persistence and Activity recreation, filter behavior, return navigation, profile saved/dirty state for both name and rescuer status, draft retained across settings navigation, Thai large text, and received SOS -> offline chat regression.
- `visual-check.txt`: two existing layout tests rerun to export review screenshots through the instrumentation output directory, including a closed received SOS fixture. Both passed.
- Cloud lint: 0 errors, 29 warnings. Warnings cover existing dependency/manifest/Compose guidance and KTX suggestions; no blocking errors.
- Visually inspected settings-network.png, 05-profile.png, 07-settings-large-text.png and 08-closed-sos.png. Closed requests show a circled cross; unchanged profile shows disabled saved button; large text remains scrollable with reachable controls.
- Installed via `adb install -r` preserving existing production app data. Version 0.6.0 / code 7 confirmed; cold launch returned Status: ok.

APK: output/apk/SOSAppPro-0.6.0-cloud-debug.apk
Bytes: 26,130,242
SHA256: 1764DE303AA89E24F4F9B17950C1CBC9D385CD8E02BA8402743D97B6E19F8982

System settings shortcuts open Android's own settings; labels/layout there vary by manufacturer. App device status refreshes on resume and with the refresh action. No notification push backend or new chat delivery transport was added in this release.

The user reported successful real-device offline connection/messaging and real Google account switching before this change; that report is recorded in docs/SETTINGS_TH.md and docs/AUTH_ACCOUNTS_TH.md.
