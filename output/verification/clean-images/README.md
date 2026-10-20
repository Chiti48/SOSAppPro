# Clean photo messages — 2026-10-20

Photo messages now hide filenames and byte sizes in Nearby and Cloud conversations. Tapping the image opens the local viewer; the redundant Nearby view button is hidden when a preview is available. Previews use image proportions and rounded corners. Captions, timestamps, delivery state, receive progress, and non-image file details remain available.

Image drafts use a simple ready label. Room previews use “รูปภาพ” for uncaptioned images. The fullscreen viewer no longer shows a filename. Stored media metadata and transfer logic are unchanged.

## Verification

- Cloud, Offline, and Offline AndroidTest builds passed.
- Existing `ChatLayoutTest` passed, including cached Cloud image opening and zoom.
- Existing Nearby navigation test passed.
- Nearby image/viewer test initially timed out waiting for decoded fullscreen content (5 seconds). The focused rerun passed in 7.058 seconds without code changes. Real-device opening and zoom were checked afterward.
- Installed `output/apk/SOSAppPro-0.10.8-clean-images-debug.apk` with `adb install -r` successfully on Samsung SM-G980F and vivo V2050, retaining data.
- Inspected actual existing photo messages on both phones: no filename, byte size, or redundant view button. Captured screenshots beside this file.
- Opened the photo and checked 150% zoom on vivo; viewer has no filename header.
- `git diff --check` passed (Git emitted existing line-ending conversion notices).

Device screenshots: `RF8N20KPZXN-clean.png`, `15728100670086M-clean.png`, `vivo-viewer.png`.
Test logs: `ui-tests.log`, `direct-recheck.log`.

Cloud tests use local fixtures; no live Cloud message was sent for this UI-only change. Photo transfer integrity was previously verified on both phones in `../physical-nearby/`.
