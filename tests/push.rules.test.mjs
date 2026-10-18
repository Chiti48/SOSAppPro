import {before, after, beforeEach, test} from 'node:test';
import {readFile} from 'node:fs/promises';
import {initializeTestEnvironment, assertSucceeds, assertFails} from '@firebase/rules-unit-testing';
import {doc, setDoc, getDoc, deleteDoc, updateDoc, serverTimestamp} from 'firebase/firestore';
let env;
before(async () => { env = await initializeTestEnvironment({projectId: 'demo-sosapppro', firestore: {rules: await readFile('firestore.rules', 'utf8')}}); });
beforeEach(() => env.clearFirestore());
after(() => env.cleanup());
const db = uid => uid ? env.authenticatedContext(uid).firestore() : env.unauthenticatedContext().firestore();
const tokenPath = `users/alice/pushTokens/${'a'.repeat(64)}`;
const token = () => ({token: 'a-valid-registration-token', updatedAt: serverTimestamp()});
const proofPath = 'sosPushSubscriptions/aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa/subscribers/alice';
const proof = () => ({body: '{}', publicKey: 'key', signature: 'signature', updatedAt: serverTimestamp()});
test('only token owner can register, refresh, read or delete', async () => {
  await assertSucceeds(setDoc(doc(db('alice'), tokenPath), token()));
  await assertSucceeds(setDoc(doc(db('alice'), tokenPath), token()));
  for (const user of ['bob', null]) {
    await assertFails(getDoc(doc(db(user), tokenPath)));
    await assertFails(setDoc(doc(db(user), tokenPath), token()));
    await assertFails(deleteDoc(doc(db(user), tokenPath)));
  }
  await assertSucceeds(deleteDoc(doc(db('alice'), tokenPath)));
});
test('reject missing fields, extra fields, invalid token IDs and stale timestamp', async () => {
  for (const value of [{token: 'x'}, {...token(), admin: true}, {...token(), token: ''}, {...token(), updatedAt: new Date(0)}])
    await assertFails(setDoc(doc(db('alice'), tokenPath), value));
  await assertFails(setDoc(doc(db('alice'), 'users/alice/pushTokens/invalid'), token()));
  await assertSucceeds(setDoc(doc(db('alice'), tokenPath), token()));
  await assertFails(updateDoc(doc(db('alice'), tokenPath), {token: 12}));
});
test('SOS subscription proof is private, owner scoped and strictly bounded', async () => {
  await assertSucceeds(setDoc(doc(db('alice'), proofPath), proof()));
  for (const user of ['bob', null]) {
    await assertFails(getDoc(doc(db(user), proofPath)));
    await assertFails(setDoc(doc(db(user), proofPath), proof()));
  }
  for (const change of [{body: ''}, {body: 'x'.repeat(12001)}, {publicKey: 'x'.repeat(513)}, {signature: null}, {admin: true}])
    await assertFails(setDoc(doc(db('alice'), proofPath), {...proof(), ...change}));
  await assertSucceeds(deleteDoc(doc(db('alice'), proofPath)));
});
