# Push access model

Existing Firestore profile, private SOS backup, Nearby backup, conversation and attachment access stays unchanged.

- `users/{uid}/pushTokens/{sha256(token)}`: owner-only read/write/delete, exactly `token` (20–4096 characters) and `updatedAt` (server timestamp). Worker registers on launch/sign-in/rotation and refreshes every 12 hours. Functions queries tokens updated in the last 30 days.
- `sosPushSubscriptions/{messageId}/subscribers/{uid}`: owner-only read/write/delete, exactly signed canonical `body`, `publicKey`, `signature` and server `updatedAt`. No client may list/read another user's proof. Functions additionally verifies EC signature and matching node/incident/device/creation time before sending an update. Rules cannot verify cryptographic signatures; tests cover this in server code.
- Chat function reads existing conversation membership and excludes the sender. New push code does not grant access to chat or private SOS documents.
- Android rejects push for any UID except the signed-in workspace, and accepts SOS updates only for an already received, signature-verified incident.

Adversarial checks: cross-account token/proof access, malformed schemas, stale timestamps, unsigned/altered proof, wrong SOS identity, sender/outside chat membership, oversized UTF-8 preview. Covered in rules and server policy tests.
