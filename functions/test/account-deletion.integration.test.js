const { test } = require('node:test');
const assert = require('node:assert/strict');
const { randomUUID } = require('node:crypto');
const { initializeApp, deleteApp } = require('firebase-admin/app');
const { getFirestore } = require('firebase-admin/firestore');
const { getStorage } = require('firebase-admin/storage');
const { deletePrivateAccountData } = require('../account-deletion');

const localOnly = process.env.FIRESTORE_EMULATOR_HOST === '127.0.0.1:8080' &&
  process.env.STORAGE_EMULATOR_HOST === 'http://127.0.0.1:9199';

test('cleanup removes nested private data, isolates re-registration and retries a partial failure', { skip: !localOnly }, async () => {
  const app = initializeApp({ projectId: 'demo-sosapppro', storageBucket: 'demo-sosapppro.appspot.com' }, randomUUID());
  const db = getFirestore(app);
  const bucket = getStorage(app).bucket();
  const uid = `deleted-${randomUUID()}`;
  const freshUid = `${uid}-new`;
  const oldDoc = db.doc(`users/${uid}/devices/device/nearbyMessages/message`);
  const tokenDoc = db.doc(`users/${uid}/pushTokens/token`);
  const freshDoc = db.doc(`users/${freshUid}/devices/device`);
  const oldFile = bucket.file(`nearby/${uid}/device/file`);
  const freshFile = bucket.file(`nearby/${freshUid}/device/file`);
  try {
    await Promise.all([oldDoc.set({ private: true }), tokenDoc.set({ token: 'old' }),
      freshDoc.set({ keep: true }), oldFile.save('old attachment'), freshFile.save('new attachment')]);
    await assert.rejects(deletePrivateAccountData(uid, db, { deleteFiles: async () => { throw new Error('temporary storage failure'); } }),
      /temporary storage failure/);
    assert.equal((await oldDoc.get()).exists, false);
    assert.equal((await tokenDoc.get()).exists, false);
    await deletePrivateAccountData(uid, db, bucket);
    await deletePrivateAccountData(uid, db, bucket);
    assert.equal((await oldFile.exists())[0], false);
    assert.equal((await freshDoc.get()).exists, true);
    assert.equal((await freshFile.exists())[0], true);
    await assert.rejects(deletePrivateAccountData('', db, bucket), /Invalid account UID/);
    await assert.rejects(deletePrivateAccountData('a/b', db, bucket), /Invalid account UID/);
  } finally {
    await db.recursiveDelete(db.doc(`users/${freshUid}`));
    await bucket.deleteFiles({ prefix: `nearby/${freshUid}/` });
    await deleteApp(app);
  }
});
