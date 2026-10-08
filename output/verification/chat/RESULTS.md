# Integrations verification — 7 October 2026 (Asia/Bangkok)

Historical report for 0.3.0. Storage has since been provisioned and chat UI updated; see [0.3.1 verification](../chat-031/RESULTS.md).

Implementation: 0.3.0 / versionCode 3; Room schema 2.

| Check | Result |
|---|---|
| Cloud and Emulator APK builds | PASS |
| lintCloudDebug | PASS; existing warnings remain |
| Protocol JVM tests | 5 passed |
| SDK config importer including Storage bucket validation | 7 passed |
| Firestore SOS + Chat + Storage authorization tests | 9 passed |
| Android physical vivo V2050 / API 33 instrumentation | 7 passed |
| Chat screen after keyboard layout refinement | 1 targeted recheck passed |
| Real Firestore rules deploy to sosapp-8a3ef | SUCCESS |
| Cloud APK installed on vivo V2050 | SUCCESS via `adb install -r`; version 0.3.0, existing data retained; MainActivity launched and no AndroidRuntime crash found |
| Real Storage provisioning/upload | PENDING — user is setting up Blaze/Storage; last bucket listing was empty |

Android tests cover: schema 1→2 preserving profile/account/UUID/SOS/outbox/receipts; persistent queued chat across DB reopen and account isolation; two independent Firebase Auth Emulator accounts joining a room and exchanging text/private file; offline queueing; retry after simulated lost ACK without rewriting the immutable file; unread state; search/filter/composer; existing SOS UI flow and font size 150%.

Test app is `th.ac.rmutt.sosapppro.emulator`; real account was not signed out or reset. Emulator results do not prove production two-user delivery, push notifications, or Nearby chat. Production chat is Cloud based; notifications are in-app badges and unread room counts. Search is over locally loaded data.

Evidence:

- [Android tests](android-tests.txt)
- [Final chat UI recheck](ui-final.txt)
- [Rules tests](rules-tests.txt)
- [Build](build.txt)
- [Chat rooms screenshot](chat-review/chat-rooms.png)
- [Conversation screenshot](chat-review/chat-conversation.png)

Screenshots contain test fixtures only. Older `ui-tests.txt` records the intermediate test harness thread failure; `android-tests.txt` and `ui-final.txt` are the passing results after the fix.

Installed APK SHA-256: `0B500105D1F2FA7A773F637AF6A925086E9432C42DA8D01EDF6C3C1FBB6D578C`
