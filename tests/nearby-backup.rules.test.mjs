import { before, after, beforeEach, test } from 'node:test';
import { readFile } from 'node:fs/promises';
import { initializeTestEnvironment, assertSucceeds, assertFails } from '@firebase/rules-unit-testing';
import { doc, setDoc, getDoc, getDocs, updateDoc, deleteDoc, collection, serverTimestamp } from 'firebase/firestore';
import { ref, uploadBytes, getBytes } from 'firebase/storage';
const device = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa';
const mid = 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb';
const parent = `users/alice/devices/${device}`;
const path = `${parent}/nearbyMessages/${mid}`;
const file = `nearby/alice/${device}/${mid}`;
let env;
before(async () => { env = await initializeTestEnvironment({projectId:'demo-sosapppro',
  firestore:{rules:await readFile('firestore.rules','utf8')}, storage:{rules:await readFile('storage.rules','utf8')}}); });
beforeEach(async () => { await env.clearFirestore(); await env.clearStorage(); });
after(async () => env.cleanup());
const db = name => env.authenticatedContext(name).firestore();
const storage = name => env.authenticatedContext(name).storage();
const register = () => env.withSecurityRulesDisabled(c => setDoc(doc(c.firestore(),parent),{nodeId:'a'.repeat(64)}));
const body = (extra={}) => ({id:mid,ownerUid:'alice',localUuid:device,nodeId:'a'.repeat(64),peerNodeId:'b'.repeat(64),mine:true,
  payload:'signed-payload',digest:'c'.repeat(64),createdAt:Date.now(),fileName:'',mime:'',bytes:0,sha256:'',storagePath:'',serverAt:serverTimestamp(),...extra});
const metadata = {contentType:'image/png',customMetadata:{sha256:'d'.repeat(64)}};
test('private immutable owner backup and owner list query',async()=>{
  await register(); await assertSucceeds(setDoc(doc(db('alice'),path),body()));
  await assertSucceeds(getDoc(doc(db('alice'),path)));
  await assertSucceeds(getDocs(collection(db('alice'),`${parent}/nearbyMessages`)));
  for (const other of [db('bob'),env.unauthenticatedContext().firestore()]) {
    await assertFails(getDoc(doc(other,path)));
    await assertFails(getDocs(collection(other,`${parent}/nearbyMessages`)));
    await assertFails(setDoc(doc(other,path),body()));
    await assertFails(deleteDoc(doc(other,path)));
  }
  for (const edit of [{ownerUid:'bob'},{createdAt:1},{payload:'x'.repeat(25000)},{mine:false},{extra:true}])
    await assertFails(updateDoc(doc(db('alice'),path),edit));
  await assertFails(deleteDoc(doc(db('alice'),path)));
});
test('reject missing parent, forged identity, types, bounds, omitted fields, extra fields and foreign file paths',async()=>{
  await assertFails(setDoc(doc(db('alice'),path),body())); await register();
  for (const extra of [{ownerUid:'bob'},{nodeId:'b'.repeat(64)},{peerNodeId:'a'.repeat(64)},{mine:'yes'},
    {payload:1},{payload:'x'.repeat(24001)},{createdAt:Date.now()+600000},{createdAt:-1},
    {digest:'bad'},{admin:true},{bytes:-1},{bytes:10485761},{storagePath:'nearby/bob/file'},
    {fileName:'photo.png',mime:'text/html',bytes:1,sha256:'d'.repeat(64),storagePath:file}])
    await assertFails(setDoc(doc(db('alice'),path),body(extra)));
  for (const key of Object.keys(body())) { const data=body(); delete data[key]; await assertFails(setDoc(doc(db('alice'),path),data)); }
});
test('attachment bytes and metadata are private, immutable and bounded',async()=>{
  await assertFails(uploadBytes(ref(storage('alice'),file),new Uint8Array([1]),metadata));
  await register();
  await assertFails(uploadBytes(ref(storage('bob'),file),new Uint8Array([1]),metadata));
  for (const bad of [{contentType:'image/png'},{contentType:'text/html',customMetadata:metadata.customMetadata},
    {contentType:'image/png',customMetadata:{sha256:'bad'}},
    {contentType:'image/png',customMetadata:{...metadata.customMetadata,admin:'yes'}}])
    await assertFails(uploadBytes(ref(storage('alice'),file),new Uint8Array([1]),bad));
  await assertFails(uploadBytes(ref(storage('alice'),file),new Uint8Array(10485761),metadata));
  await assertSucceeds(uploadBytes(ref(storage('alice'),file),new Uint8Array([1,2,3]),metadata));
  await assertSucceeds(setDoc(doc(db('alice'),path),body({fileName:'photo.png',mime:'image/png',bytes:3,sha256:'d'.repeat(64),storagePath:file})));
  await assertSucceeds(getBytes(ref(storage('alice'),file)));
  await assertFails(getBytes(ref(storage('bob'),file)));
  await assertFails(getBytes(ref(env.unauthenticatedContext().storage(),file)));
  await assertFails(uploadBytes(ref(storage('alice'),file),new Uint8Array([4,5,6]),metadata));
});
