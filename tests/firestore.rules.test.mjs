import { before, after, beforeEach, test } from 'node:test';
import { readFile } from 'node:fs/promises';
import { initializeTestEnvironment, assertSucceeds, assertFails } from '@firebase/rules-unit-testing';
import { doc, setDoc, getDoc, updateDoc, deleteDoc, serverTimestamp } from 'firebase/firestore';

const device = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa';
const id = 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb';
const path = `users/alice/devices/${device}`;
const profile = (extra = {}) => ({ localUuid: device, ownerUid: 'alice', nodeId: 'a'.repeat(64), displayName: 'Alice',
  rescuer: false, deleted: false, revision: 1, createdAt: 1000, updatedAt: 1000, serverUpdatedAt: serverTimestamp(), ...extra });
const message = (extra = {}) => ({ id, localUuid: device, ownerUid: 'alice', nodeId: 'a'.repeat(64), payload: 'signed payload',
  active: true, deleted: false, revision: 1, createdAt: 1000, updatedAt: 1000, serverUpdatedAt: serverTimestamp(), ...extra });
let env;
before(async () => { env = await initializeTestEnvironment({ projectId: 'demo-sosapppro', firestore: { rules: await readFile('firestore.rules', 'utf8') } }); });
beforeEach(async () => { await env.clearFirestore(); });
after(async () => { await env.cleanup(); });
const alice = () => env.authenticatedContext('alice').firestore();
test('profile create/read/update/tombstone/restore', async () => {
  const ref = doc(alice(), path);
  await assertSucceeds(setDoc(ref, profile()));
  await assertSucceeds(getDoc(ref));
  await assertSucceeds(updateDoc(ref, { displayName: 'New', revision: 2, serverUpdatedAt: serverTimestamp() }));
  await assertSucceeds(updateDoc(ref, { displayName: '', rescuer: false, deleted: true, revision: 3, serverUpdatedAt: serverTimestamp() }));
  await assertSucceeds(updateDoc(ref, { displayName: 'Restored', deleted: false, revision: 4, serverUpdatedAt: serverTimestamp() }));
  await assertFails(deleteDoc(ref));
});
test('anonymous and cross-account access denied', async () => {
  await setDoc(doc(alice(), path), profile());
  for (const db of [env.unauthenticatedContext().firestore(), env.authenticatedContext('bob').firestore()]) {
    await assertFails(getDoc(doc(db, path)));
    await assertFails(setDoc(doc(db, path), profile({ revision: 2 })));
  }
});
test('reject privilege injection, oversize, invalid type and forged ownership', async () => {
  for (const extra of [{ admin: true }, { displayName: 'x'.repeat(41) }, { rescuer: 'true' }, { ownerUid: 'bob' }, { revision: 0 }, { deleted: true }])
    await assertFails(setDoc(doc(alice(), path), profile(extra)));
});
test('immutable identity, timestamp, and monotonic revisions', async () => {
  const ref = doc(alice(), path); await setDoc(ref, profile());
  for (const extra of [{ revision: 1 }, { revision: 2, nodeId: 'b'.repeat(64) }, { revision: 2, createdAt: 999 }, { revision: 2, updatedAt: 999 }])
    await assertFails(updateDoc(ref, { ...extra, serverUpdatedAt: serverTimestamp() }));
});
test('SOS CRUD and cancellation cannot be resurrected', async () => {
  const db = alice(); await setDoc(doc(db, path), profile());
  const ref = doc(db, `${path}/messages/${id}`);
  await assertSucceeds(setDoc(ref, message()));
  await assertSucceeds(getDoc(ref));
  await assertSucceeds(updateDoc(ref, { payload: 'updated', revision: 2, serverUpdatedAt: serverTimestamp() }));
  await assertSucceeds(updateDoc(ref, { active: false, revision: 3, serverUpdatedAt: serverTimestamp() }));
  await assertFails(updateDoc(ref, { active: true, revision: 4, serverUpdatedAt: serverTimestamp() }));
  await assertSucceeds(updateDoc(ref, { deleted: true, revision: 4, serverUpdatedAt: serverTimestamp() }));
  await assertFails(updateDoc(ref, { deleted: false, revision: 5, serverUpdatedAt: serverTimestamp() }));
  await assertFails(deleteDoc(ref));
});
test('SOS requires owned registered device and bounded payload', async () => {
  const db = alice(); const ref = doc(db, `${path}/messages/${id}`);
  await assertFails(setDoc(ref, message()));
  await setDoc(doc(db, path), profile());
  for (const extra of [{ payload: 'x'.repeat(12001) }, { nodeId: 'b'.repeat(64) }, { deleted: true, active: true }, { id: device }, { extra: true }])
    await assertFails(setDoc(ref, message(extra)));
  await setDoc(ref, message());
  await assertFails(getDoc(doc(env.authenticatedContext('bob').firestore(), `${path}/messages/${id}`)));
});
