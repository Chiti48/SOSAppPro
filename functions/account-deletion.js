/** Auth UID is supplied by the deletion event, never by a client request. Safe to retry. */
async function deletePrivateAccountData(uid, db, bucket) {
  if (typeof uid !== 'string' || !uid || uid.includes('/')) throw new Error('Invalid account UID');
  // A newly registered account has a different UID, even when using the same Google/email identity.
  await db.recursiveDelete(db.collection('users').doc(uid));
  await bucket.deleteFiles({ prefix: `nearby/${uid}/` });
  // Shared conversations and already delivered messages remain with their recipients.
}

module.exports = { deletePrivateAccountData };
