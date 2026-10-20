# Physical offline photo test — 2026-10-20

Installed `SOSAppPro-0.10.8-profile-pages-debug.apk` on Samsung SM-G980F and vivo V2050, version code 21. Existing profiles and chat history were retained.

Both phones had **no active default network**, Wi-Fi enabled but disconnected from a router. Nearby was enabled from the app. The existing Milk / Posade nearby conversation showed a direct connection. No SOS was created for this test.

## Actual device results

The same synthetic 2048 × 1536 JPEG (2,763,987 bytes) was selected with each phone's document picker through the normal chat composer.

| Direction | Imported image | Complete delivery observed by | Result |
| --- | ---: | ---: | --- |
| Samsung → vivo | 155,174 bytes | 10.875 seconds | Receiver file and sender ACK verified |
| vivo → Samsung | 155,619 bytes | 10.891 seconds | Receiver file and sender ACK verified |

These are **observation upper bounds from pressing Send**, including ADB/database sampling overhead, not exact radio transfer durations. Incomplete delivery was observed in the earlier samples at roughly 5 seconds. Import/compression happened before Send. Each direction was tested once, with the phones already connected. This is not a before/after physical speed benchmark or a test of long-distance, multi-hop, interruption recovery, or video transfer.

For each message, the receiver's complete file SHA-256 matched the sender's file and signed media manifest; both database records had `delivered = 1`. Final network checks still showed no default network and no router Wi-Fi connection. Screenshots show the actual received photo and the sender's delivery tick.

The image transmitted was about 94.4% smaller than the selected original. The small difference between the two compressed outputs is from the phone image-processing paths; each transmitted file matches its own recipient exactly.

## Profile smoke check

On both physical phones, Profile opens its overview with separate Edit profile, Cloud account, and Device entries. Edit profile opens a separate page with a back button, name/status controls, and no bottom navigation. No profile values or account ownership were changed by this check. Earlier emulator coverage for the full navigation remains in `../profile-pages/`.

## Evidence

- `OFFLINE-TEST-SAMSUNG-01.json` and `OFFLINE-TEST-VIVO-01.json`: recorded delivery samples and hashes.
- `device-state.txt`: installed version and final offline network state.
- `RF8N20KPZXN-completed.png`, `15728100670086M-completed.png`: completed real chat transfers.
- `samsung-profile-edit.png`, `vivo-profile-edit.png`: separate Profile edit pages.
- `device_probe.py`: read-only app database sampling via ADB; Send mode taps the explicitly supplied screen coordinate. Database copies exist only in temporary directories. It does not inject messages or modify app databases.

In the first incomplete sample, the original probe captured a 106-byte ADB `cat` error response because the final `.bin` did not yet exist; it is not received image data. The probe now verifies file size and manifest hash before recording a completed file. Raw samples are retained unchanged; completed-file samples are valid and match exactly.

The two clearly labelled test messages and synthetic photo remain on the phones for inspection. Internet/radio settings were left as prepared for the test.
