# Push verification — 17 October 2026

## Delivered

- Installed Cloud debug 0.10.1 (versionCode 14) on the connected V2050, Android 13, primary user. Updated in place; no uninstall or data clear. Launch and existing profile confirmed in `device-installed.png`. Notification permission was already granted.
- `pushChatMessage` and `pushSosUpdate` deployed successfully as Node.js 22, generation 2 functions in `asia-southeast1`, project `sosapp-8a3ef`. Both report ACTIVE. Owner-scoped Firestore rules deployed successfully.
- Registered the physical device's FCM token in production Firestore. Server FCM dry-run passed. No token or authentication credential is included in this report.
- Sent a clearly labeled notification-only FCM self-test to that device while the app was backgrounded; Android posted it on `received_chat` at HIGH importance (`device-notification.txt`). This verifies actual FCM delivery, not a local simulated notification. Process termination/force-stop delivery was not claimed or tested.
- Created isolated synthetic chat and signed SOS records, with a synthetic recipient UID pointing only to the connected device token. Both actual Firestore triggers delivered to FCM: `accepted: 1, failed: 0` (`trigger-delivery.txt`). The Android device completed two `PushReceiveWorker` jobs with WorkManager state 2 (SUCCEEDED), and correctly did not display cross-account synthetic messages. All five synthetic Firestore documents were deleted afterwards (`trigger-cleanup.txt`). No message was sent to another person's device or added to a real conversation.

## Tests and builds

- Server policy tests: 5 passed, covering chat recipient scope, valid/forged SOS proof, matching incident identity, exact signed JSON bytes and UTF-8 payload limits.
- Firestore/Storage rule regression and new Push rules: 16 passed. Expected PERMISSION_DENIED entries are negative assertions.
- Android emulator tests: 6 passed (`PushNotificationTest`, `ChatNotificationTest`, `SosNotificationTest`), covering duplicate push/listener delivery, account isolation/logout, expired messages, signed SOS revisions and existing Nearby notifications.
- JVM tests: 17 passed; XML results included.
- Cloud, Emulator, Android test and Offline debug APK builds passed. Final Cloud/Offline rebuild included subscription registration dedup and Android 8–11 expedited-work foreground support.
- Cloud lint: 0 errors, 43 warnings. `git diff --check` passed.

Initial deployment needed retry after Eventarc service-agent permissions propagated. The subsequent deployment and final observability update succeeded. These initial failures are retained separately and are not counted as successful deployments.

## APKs

- `../../apk/SOSAppPro-0.10.1-push-cloud-debug.apk` — installed on device.
  SHA-256: `CB40E789B077605C7EEDDD0E23DE5BB99FADBD0CF742187863F3816674D0ECCF`
- `../../apk/SOSAppPro-0.10.1-offline-debug.apk` — Nearby-only build; not installed on the phone.
  SHA-256: `F45452DCA6AB11BF54B220174DABD6FB47985F87F95DD50C80692F8254A4E0F3`

Push requires internet, Google Play services, a signed-in Cloud account and notifications enabled. SOS updates require an already received incident registered while online, and the origin's new revision synced to Cloud. Force-stop still requires manually reopening the app. Manufacturer battery restrictions and FCM delivery delays remain possible. Nearby continues to require its own service and route.
