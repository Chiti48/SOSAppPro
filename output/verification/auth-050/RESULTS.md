# Auth/account switching 0.5.0 — verification

Date: 2026-10-08
Device: vivo V2050, Android 13 (15728100670086M)

## Final result

`verified.txt`: BUILD SUCCESSFUL. 13 Android instrumentation tests passed, 0 failed/skipped. JVM ProtocolTest: 5 passed. Cloud lint: 0 errors, 26 warnings (dependency updates, existing manifest/Compose guidance, two suggestions to use SharedPreferences KTX; explicit commit is retained to check persistence failure).

Verified behaviors:
- Guest history adopted by its first new account; account A/B have different databases, local UUIDs and signing keys.
- A -> B -> A restores A's SOS, profile and private chat history; B cannot see A's records or outbox.
- Workspace map and data survive reopening; existing bound legacy data retains ownership; interrupted adoption reserves data for the intended account.
- Active SOS blocks sign-out and sign-in before authentication is invoked.
- Old-account Cloud upload rejected after switching; wrong-password attempt preserves the prior account/session.
- Real profile UI sign-out opens the login form, switches to B and restores A. Button disabled until SOS is closed.
- Offline Nearby chat protocol/ACK/reconnect/database migration and received-SOS-to-chat UI regression tests pass.
- Existing offline SOS/profile UI and Auth/Firestore emulator CRUD/outbox receipt tests pass.

Intermediate `ui-and-lint.txt` and `final-checks.txt` contain UI test timing failures (assertions before asynchronous UI state caught up). Tests now await visible login fields/button enabled state and the cleared chat input; final combined run is green. `ui-final.txt` is an earlier passing UI-only run.

## Installation

Installed using `adb install -r`, preserving production app data. `installed-version.txt` confirms versionName 0.5.0, versionCode 6. `launch.txt` confirms cold start Status: ok. Process remained running; recent AndroidRuntime error log was empty.

APK: output/apk/SOSAppPro-0.5.0-cloud-debug.apk
Size: 26,068,268 bytes
SHA256: 5FFE77983A2198B7A636222501D43DE8A63CDD29B8542F36222CFEE4A569E9CA

## Limits

Firebase Authentication tests used local Auth/Firestore emulators and synthetic accounts. No real Google account was selected or authenticated by automation. Google account chooser/credential state clearing still needs a manual check with the phone owner's Google accounts. Signing in requires internet; previously signed-in users can continue local SOS/Nearby chat offline. Logging out pauses that account's remaining Cloud and Nearby queues until it signs in again.

Final evidence: instrumentation-results.xml, unit-results.xml, lint.txt, auth-account-restored.png.
