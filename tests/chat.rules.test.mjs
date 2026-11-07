import { before, after, beforeEach, test } from 'node:test';
import { readFile } from 'node:fs/promises';
import { initializeTestEnvironment, assertSucceeds, assertFails } from '@firebase/rules-unit-testing';
import { doc, setDoc, getDoc, getDocs, updateDoc, deleteDoc, deleteField, Timestamp, collection, query, where, orderBy, limit, documentId, serverTimestamp } from 'firebase/firestore';
import { ref, uploadBytes, getBytes } from 'firebase/storage';
const room = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa';
const mid = 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb';
const rp = `conversations/${room}`;
const mp = `${rp}/messages/${mid}`;
let env;
before(async()=> { env=await initializeTestEnvironment({projectId:'demo-sosapppro',
  firestore:{rules:await readFile('firestore.rules','utf8')},storage:{rules:await readFile('storage.rules','utf8')}}); });
beforeEach(async()=> {await env.clearFirestore(); await env.clearStorage();});
after(async()=>env.cleanup());
const db = name=>env.authenticatedContext(name).firestore();
const storage = name=>env.authenticatedContext(name).storage();
const create = ()=>setDoc(doc(db('alice'),rp),{ownerUid:'alice',memberUids:['alice'],title:'Help',createdAt:serverTimestamp()});
const join = ()=>updateDoc(doc(db('bob'),rp),{memberUids:['alice','bob']});
const body = (extra={})=>({senderUid:'alice',senderName:'Alice',text:'Hello',createdAt:Date.now(),serverAt:serverTimestamp(),fileName:'',mime:'',bytes:0,storagePath:'',...extra});

test('only recipient can set an immutable server-timed read receipt without editing content', async()=> {
  await create(); await join();
  await assertFails(setDoc(doc(db('alice'),mp),body({readAt:serverTimestamp()})));
  await setDoc(doc(db('alice'),mp),body());
  await assertFails(updateDoc(doc(db('alice'),mp),{readAt:serverTimestamp()}));
  await assertFails(updateDoc(doc(db('eve'),mp),{readAt:serverTimestamp()}));
  await assertFails(updateDoc(doc(env.unauthenticatedContext().firestore(),mp),{readAt:serverTimestamp()}));
  await assertFails(updateDoc(doc(db('bob'),mp),{readAt:Timestamp.fromMillis(1)}));
  await assertFails(updateDoc(doc(db('bob'),mp),{readAt:serverTimestamp(),text:'changed'}));
  await assertSucceeds(updateDoc(doc(db('bob'),mp),{readAt:serverTimestamp()}));
  await assertSucceeds(getDocs(query(collection(db('alice'),`${rp}/messages`),where('readAt','>',Timestamp.fromMillis(0)))));
  await assertFails(updateDoc(doc(db('bob'),mp),{readAt:serverTimestamp()}));
  await assertFails(updateDoc(doc(db('bob'),mp),{readAt:deleteField()}));
});
test('single-use invitation, member query and message read/write',async()=>{
  await assertSucceeds(create());
  await assertSucceeds(getDoc(doc(db('bob'),rp)));
  await assertFails(getDocs(collection(db('bob'),'conversations')));
  await assertSucceeds(join());
  await assertFails(getDoc(doc(db('eve'),rp)));
  await assertFails(updateDoc(doc(db('eve'),rp),{memberUids:['alice','eve']}));
  await assertSucceeds(getDocs(query(collection(db('bob'),'conversations'),where('memberUids','array-contains','bob'))));
  await assertSucceeds(setDoc(doc(db('alice'),mp),body()));
  await assertSucceeds(getDoc(doc(db('bob'),mp)));
  await assertSucceeds(getDocs(query(collection(db('bob'),`${rp}/messages`),orderBy('serverAt','desc'),orderBy(documentId(),'desc'),limit(100))));
  await assertFails(getDoc(doc(db('eve'),mp)));
  await assertFails(getDoc(doc(env.unauthenticatedContext().firestore(),mp)));
});
test('reject forged ownership, membership changes, content edits and invalid schema',async()=>{
  await assertFails(setDoc(doc(db('alice'),rp),{ownerUid:'bob',memberUids:['bob'],title:'Bad',createdAt:serverTimestamp()}));
  await create();
  await assertFails(updateDoc(doc(db('alice'),rp),{memberUids:['alice','bob']}));
  await assertFails(updateDoc(doc(db('bob'),rp),{memberUids:['bob','alice']}));
  await assertFails(updateDoc(doc(db('bob'),rp),{memberUids:['alice','bob'],title:'Hijack'}));
  await join();
  for(const extra of [{senderUid:'bob'},{admin:true},{text:'x'.repeat(2001)},{bytes:2},{mime:'text/html'},{text:''},{createdAt:Date.now()+600000}])
    await assertFails(setDoc(doc(db('alice'),mp),body(extra)));
  await setDoc(doc(db('alice'),mp),body());
  await assertFails(updateDoc(doc(db('alice'),mp),{text:'edited'}));
  await assertFails(deleteDoc(doc(db('alice'),mp)));
});
test('private attachments: allowed types, immutable bytes, no cross-room reads',async()=>{
  await create(); await join();
  const path=`chat/${room}/alice/${mid}`;
  await assertFails(uploadBytes(ref(storage('bob'),path),new Uint8Array([1]),{contentType:'image/png'}));
  await assertFails(uploadBytes(ref(storage('alice'),path),new Uint8Array([1]),{contentType:'text/html'}));
  await assertFails(uploadBytes(ref(storage('alice'),path),new Uint8Array(10485761),{contentType:'image/png'}));
  await assertSucceeds(uploadBytes(ref(storage('alice'),path),new Uint8Array([1,2,3]),{contentType:'image/png'}));
  await assertFails(getBytes(ref(storage('bob'),path)));
  await assertSucceeds(setDoc(doc(db('alice'),mp),body({fileName:'photo.png',mime:'image/png',bytes:3,storagePath:path})));
  await assertSucceeds(getBytes(ref(storage('bob'),path)));
  await assertFails(getBytes(ref(storage('eve'),path)));
  await assertFails(uploadBytes(ref(storage('alice'),path),new Uint8Array([4,5,6]),{contentType:'image/png'}));
});

test('video, voice, contact and office files preserve membership and immutable access',async()=>{
  await create(); await join();
  const accepted=['video/mp4','audio/mp4','text/vcard','application/vnd.openxmlformats-officedocument.wordprocessingml.document'];
  for(let i=0;i<accepted.length;i++) {
    const id=`cccccccc-cccc-4ccc-8ccc-${String(i).padStart(12,'0')}`;
    const path=`chat/${room}/alice/${id}`;
    await assertSucceeds(uploadBytes(ref(storage('alice'),path),new Uint8Array([1,2,3]),{contentType:accepted[i]}));
    await assertSucceeds(setDoc(doc(db('alice'),`${rp}/messages/${id}`),body({fileName:'attachment',mime:accepted[i],bytes:3,storagePath:path})));
    await assertSucceeds(getBytes(ref(storage('bob'),path)));
    await assertFails(getBytes(ref(storage('eve'),path)));
    await assertFails(updateDoc(doc(db('alice'),`${rp}/messages/${id}`),{mime:'text/html'}));
  }
  for(const mime of ['text/html','image/svg+xml','application/vnd.android.package-archive']) {
    await assertFails(uploadBytes(ref(storage('alice'),`chat/${room}/alice/${mid}`),new Uint8Array([1]),{contentType:mime}));
    await assertFails(setDoc(doc(db('alice'),mp),body({fileName:'bad',mime,bytes:1,storagePath:`chat/${room}/alice/${mid}`})));
  }
});
