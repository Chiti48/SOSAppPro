# Offline image transfer and in-app viewer

Verified on 2026-10-16.

Changes:
- Media uses the authenticated direct Nearby connection even when the recipient also supports Mesh. Mesh store-and-forward remains the fallback when the recipient disconnects.
- Receivers request missing bytes after reconnection using the existing signed OFFSET protocol, including when a sender waits for an offset rather than resending the manifest.
- Sending in Nearby chat requests network enablement when it is off.
- Image thumbnails and image buttons open the local in-app viewer, with pinch/pan, zoom controls, and close/back navigation. Cached Cloud-room images use the same viewer without another download.

Validation:
- Emulator and Cloud debug APK builds succeeded; Android lint completed with no errors.
- 9 unit tests passed.
- 18 Android instrumentation tests passed (see instrumentation.txt). These include 2.4 MB media interrupted mid-transfer, receiver-driven recovery, lost acknowledgment, checksum/corruption checks, encrypted Mesh fallback, partial-image UI, opening images, zooming, and returning to chat.
- Visually inspected offline-image-viewer.png and cloud-image-in-app.png. The noise pattern in the offline screenshot is the deliberately generated test image.
- Installed the Cloud debug APK with adb install -r on Vivo V2050 and launched MainActivity successfully. Package th.ac.rmutt.sosapppro, version 0.9.0 (12), updated at 20:22:45 local time.
- APK: ../../SOSAppPro-offline-images-cloud-debug.apk
- SHA-256: 0C2C4210C8305036CE9664266BD4257F9F47B2F225D6D6A168F89F23278829AE

Limitations:
- Transfer verification uses simulated authenticated links on Android; a live radio transfer between two physical phones was not performed.
- Existing partial files still need a connection to the original sender or a carrier holding the remaining data. Bluetooth/Wi-Fi and Nearby permissions are required; internet and a Cloud login are not required for Nearby chat.
- Uncached attachments in Cloud rooms still require internet to download before local viewing.
