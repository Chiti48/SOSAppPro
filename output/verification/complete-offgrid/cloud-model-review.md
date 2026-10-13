# Cloud model and access review

Existing Standard database: sosapp-8a3ef/(default), asia-southeast1. Retain existing account workspace and device registration.

Existing paths: users/{uid}/devices/{uuid} profile, messages/{uuid} owner SOS, conversations/{uuid} two-member invites, conversations/{uuid}/messages/{uuid}, Storage chat/{room}/{sender}/{message}. Existing queries use membership array-contains; messages order by serverAt and document ID, limit 100. Existing schemas and queries remain unchanged.

New private backup: users/{uid}/devices/{uuid}/nearbyMessages/{uuid}. Owner get/list; create only after parent registration. Immutable payload, payload SHA-256, peer identity, direction, device node, client creation time. File metadata includes name, allowed MIME, size 1..10MiB, SHA-256, exact owner/device/message Storage path. Text has empty file fields. Server timestamp required on create. Updates/deletes denied; duplicate upload reads and compares the existing immutable document in a server transaction. No group or recipient access to this owner's backup.

Storage nearby/{uid}/{device}/{message}: owner read/create, registered parent device required, bounded size/MIME and checksum metadata; bytes/metadata immutable. Existing upload is reused only after size, type and server MD5 match the local file. Firestore backup is committed only after Storage confirmation.

Android: direct-message Room rows gain cloudSynced and cloudError. Pending excludes incomplete received attachments. Account gate validates auth UID against local owner. Stable message IDs prevent duplicate history. WorkManager retries network failures; UI keeps local delivery separate from backup status.

Security verification passed: 13 rule tests across the existing and new collections, including unauthenticated queries, cross-account read/write, immutable update, forged owner/node/path, invalid types/limits, omissions and extra fields, timestamp, missing parent, allowed owner list, and Storage protection after the backup receipt exists. New rules compiled in Firebase CLI dry-run and were deployed to sosapp-8a3ef on 14 October 2026.

The adversarial attempts in nearby-backup.rules.test.mjs were denied. Existing tests continue to cover profile privilege/schema pollution, revision transitions, membership changes and tombstones. Counters are not present in the new model. Created-at timestamps from offline devices permit historical times but reject nonpositive and excessively future values. Firestore rules validate the envelope schema, not the ECDSA contents; the Android client verifies signatures before backing up into its own account. No cross-owner ingestion is granted.

One early test exposed that checking only Storage create/update actions was insufficient for overwrite retries in the emulator. The final rule additionally denies creation after the immutable Firestore receipt exists. The app reads server metadata and checks size, content type, checksum metadata and server MD5 before committing that receipt. This is backup integrity validation, not a proof of the remote sender's civil identity.

I've set up prototype Security Rules to keep the data in Firestore safe. They are designed to be secure for account-owned backups by restricting access to the owner and validating immutable content and file paths. However, you should review and verify them before broadly sharing your app. If you'd like, I can help you harden these rules.
