# Nearby private chat verification — 8 October 2026 (Asia/Bangkok)

Version 0.4.0 / versionCode 5, Room schema 3. Android device: vivo V2050 / Android 13.

## Delivered behavior

- Tapping a received SOS card opens a private offline conversation with its origin device, without Google sign-in or an invitation code.
- Incoming messages create a reply room automatically. Rooms persist in the offline chat tab; Cloud chat remains available through its own button.
- Messages persist before transmission. Recipient ACK follows a Room transaction; retries after lost ACK do not duplicate messages. Transport success alone never marks delivery.
- Routing uses the signed SOS origin key fingerprint, not a display name or transient endpoint ID. Fresh challenge proofs bind that identity to the Nearby raw authentication token for the specific connection. Messages and receipts are signed and addressed to one device.
- Chat is direct Nearby text only. It is not broadcast, relayed over multiple hops, or uploaded to Firebase. Nearby provides transport encryption; this does not implement multi-hop E2EE.

## Evidence

| Check | Result | Evidence |
|---|---|---|
| Cloud APK build and lint | PASS; existing warnings remain | `build-final.txt` |
| Existing JVM protocol suite | 5 passed, 0 failed | `protocol-tests.xml` |
| Direct chat data/protocol tests | 5 passed | `final-verification.txt`, `DirectChatTest.kt` |
| Tap SOS → type → queue → reopen room without login | PASS | `ui-layout-fix.txt`, `final-verification.txt`, `offline-conversation.png` |
| Existing offline SOS and migration tests | 5 passed | `final-verification.txt` |
| Existing chat/SOS UI regression tests | 3 passed, 0 failed on final rerun | `existing-ui-final.txt`, `existing-ui-tests.xml` |
| Install over existing production package | PASS; version 0.4.0 confirmed; activity launch successful | `install.txt` |
| AndroidRuntime after launch | No fatal exception in captured process log | `cloud-runtime.txt` |

All **14 unique Android tests** passed across the final combined run and targeted reruns. The combined run had two existing UI test failures while the phone was locked; test-only activity flags were added so synthetic UI fixtures can render while locked, and all three existing UI tests then passed. Earlier manual attempts and intermediate logs are retained. Production activity lock-screen behavior was not changed.

The new conversation initially exposed a nested layout problem when updating read status and scrolling after a database suspension. Read marking now runs separately on the IO dispatcher; scrolling requests the next layout instead of forcing immediate remeasurement during resize. The new UI test passed afterward. An experimental runtime dependency patch was reverted; final dependencies remain unchanged.

The five direct-chat tests cover queue/reply-room persistence, schema 2→3 data preservation, actual Android Keystore signing, signed-recipient checks, changed payloads, stale/cross-connection identity proofs, incorrect ACK digests, two-way message exchange, same-name third-device isolation, lost ACK/reconnect deduplication, and unread state. Radio delivery is represented by an in-process transport using the production protocol handler and real Room databases.

## APK

`output/apk/SOSAppPro-0.4.0-cloud-debug.apk`

SHA-256: `A67D419DD370C97661019BBD3CC93B5FC11F4AEAFE32BFD59CE5C48E29895815`

Installed using `adb install -r`, without uninstalling or clearing the production app's data. Both communicating phones must be updated to 0.4.0.

## Remaining physical validation

Only one physical phone was attached during this work. These tests do not prove private-chat radio exchange between two physical phones. Follow `docs/OFFLINE_CHAT_TH.md` to verify two-way messages, disconnect/reconnect, and destination delivery status on two updated devices with internet disabled. If the SOS origin is only reachable through another relay device, chat stays queued until it is directly connected.
