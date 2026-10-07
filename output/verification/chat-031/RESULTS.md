# Chat UI and Storage verification — 8 October 2026 (Asia/Bangkok)

Implementation: 0.3.1 / versionCode 4; Room schema remains 2.

## Production backend

- Project `sosapp-8a3ef`; Firestore `(default)` Standard in `asia-southeast1`.
- User-provisioned bucket `sosapp-8a3ef.firebasestorage.app` in `US-WEST1`, configured in ignored `cloud.properties`.
- Firestore and Storage rules deployed successfully.
- Granted and verified `roles/firebaserules.firestoreServiceAgent` for `service-452977707582@gcp-sa-firebasestorage.iam.gserviceaccount.com`. This is required for Storage rules to look up room membership in Firestore; the noninteractive CLI deployment skips this check.
- Real bucket smoke test: uploaded a unique synthetic text object, downloaded and compared its contents, then deleted only that object using a generation precondition. PASS. Authentication: existing Firebase CLI IAM account. This verifies the real bucket transport, not client Security Rules or two real Google users.
- Firestore/Storage member authorization tests: 9 passed on Emulator.
- SDK configuration importer: 7 passed. Protocol JVM tests: 5 passed.

## Device and UI

- Connected device is Huawei STK-L22, Android API 29 (replaces the previously connected vivo).
- Room cards with avatar, last message/time and unread badge; aligned message bubbles; day separators; explicit Cloud receipt status; private image preview; file size/open action; revised composer.
- Image decode reads dimensions first, then downsamples to at most 1024 pixels per dimension. No public Storage download URLs are generated.
- Initial seven-test physical-device run: six passed, attachment exchange timed out because Android reported no active network. Firebase Storage SDK waits for network even though Auth/Firestore can reach the Emulator through USB reverse ports. UI, migration, queue persistence, and existing SOS checks passed. See `android-tests.txt` for this initial run.
- After the user connected Wi-Fi, targeted ChatLayoutTest + ChatIntegrationTest rerun: **OK (3 tests)** in 9.863s. File exchange, offline text queue, member download, unread state, persistence and lost-ACK retry passed (`android-final.txt`). Across the runs all seven unique Android tests passed.
- Cloud and Emulator builds and `lintCloudDebug` passed. Existing unrelated lint warnings remain.
- Cloud APK installed with `adb install -r`; Huawei package manager confirms versionName 0.3.1 / versionCode 4. MainActivity launched successfully; no AndroidRuntime error for its process. This was a fresh production installation on this Huawei, not the old vivo account. Google sign-in is still needed on this phone to use live chat.
- Final Android 10 keyboard resize refinement: chat scroll follows the viewport size after keyboard layout. Targeted ChatLayoutTest passed again (`ui-final.txt`, 1 test), with the newest image and send button visible. Final APK reinstalled at 00:50 Bangkok and MainActivity confirmed foreground.

Final installed Cloud APK SHA-256: `2F579EEC137CC712B53ABFE9E7268888FE857102B09AA8223D2080A463C7F7B3`.

Evidence: [final build](build-final.txt), [Android chat tests](android-final.txt), [final UI check](ui-final.txt), [rules](rules-tests.txt), [room list](chat-review/chat-rooms.png), [message and image preview](chat-review/chat-attachments.png), [composer with keyboard](chat-review/chat-conversation.png).

Screenshots contain synthetic fixtures only, using a separate `.emulator` package. Production app data is not cleared. Cloud chat uses in-app unread badges; push, read receipts and Nearby chat are outside this implementation.
