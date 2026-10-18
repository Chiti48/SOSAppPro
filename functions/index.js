const { initializeApp } = require('firebase-admin/app');
const { getFirestore, FieldPath } = require('firebase-admin/firestore');
const { getMessaging } = require('firebase-admin/messaging');
const { getStorage } = require('firebase-admin/storage');
const functionsV1 = require('firebase-functions/v1');
const { deletePrivateAccountData } = require('./account-deletion');
const { onDocumentCreated, onDocumentWritten } = require('firebase-functions/v2/firestore');
const { verifiedSos, canReceiveSos, chatRecipients, preview } = require('./push-policy');

initializeApp();
const db = getFirestore();
const options = { region: 'asia-southeast1', retry: true, maxInstances: 5, timeoutSeconds: 120 };
const DAY = 86400000;

// Auth deletion is independent of the device staying online. Retry partial cleanup safely.
exports.deleteAccountData = functionsV1.region('asia-southeast1')
  .runWith({ failurePolicy: true, maxInstances: 5, timeoutSeconds: 540 })
  .auth.user().onDelete(user => deletePrivateAccountData(user.uid, db, getStorage().bucket()));

async function sendToUser(uid, data, ttl = DAY, priority = 'high') {
  // Expired installations do not receive private content indefinitely.
  const tokens = await db.collection('users').doc(uid).collection('pushTokens')
    .where('updatedAt', '>', new Date(Date.now() - 30 * DAY)).get();
  for (let i = 0; i < tokens.docs.length; i += 500) {
    const batch = tokens.docs.slice(i, i + 500);
    if (!batch.length) continue;
    const result = await getMessaging().sendEachForMulticast({
      tokens: batch.map(doc => doc.get('token')),
      data: {...data, accountUid: uid},
      android: {priority, ttl: Math.max(0, Math.min(ttl, DAY)), restrictedPackageName: 'th.ac.rmutt.sosapppro'},
    });
    console.info('Push delivery result', {kind: data.kind, accepted: result.successCount, failed: result.failureCount});
    let retry = false;
    await Promise.all(result.responses.map(async (response, index) => {
      if (response.success) return;
      const code = response.error?.code;
      if (['messaging/registration-token-not-registered', 'messaging/invalid-registration-token', 'messaging/invalid-argument'].includes(code)) {
        await batch[index].ref.delete();
      } else { console.warn('FCM delivery failed', code); retry = true; }
    }));
    // Retry transient failures; Android deduplicates already delivered event IDs.
    if (retry) throw new Error('Retry FCM delivery');
  }
}

exports.pushChatMessage = onDocumentCreated({...options, document: 'conversations/{roomId}/messages/{messageId}'}, async event => {
  const message = event.data?.data();
  if (!message) return;
  const serverAt = message.serverAt?.toMillis();
  if (!serverAt || Date.now() - serverAt > DAY) return;
  const room = await db.collection('conversations').doc(event.params.roomId).get();
  for (const uid of chatRecipients(room.data(), message.senderUid)) {
    await sendToUser(uid, {kind: 'chat', roomId: event.params.roomId, messageId: event.params.messageId,
      senderUid: message.senderUid, senderName: preview(message.senderName, 160),
      text: preview(message.text), fileName: preview(message.fileName, 480), serverAt: String(serverAt)},
    DAY - (Date.now() - serverAt));
  }
});

exports.pushSosUpdate = onDocumentWritten({...options, document: 'users/{uid}/devices/{deviceId}/messages/{messageId}'}, async event => {
  const after = event.data?.after;
  if (!after?.exists) return;
  const message = after.data();
  if (event.data.before.exists && message.revision <= event.data.before.get('revision')) return;
  const body = verifiedSos(message.payload);
  if (!body || body.id !== event.params.messageId || body.localUuid !== event.params.deviceId ||
      body.originNodeId !== message.nodeId || body.revision !== message.revision || body.expiresAt <= Date.now()) return;
  // Ignore an old event when a newer revision is already stored.
  if ((await after.ref.get()).get('revision') !== body.revision) return;
  if (Buffer.byteLength(message.payload) > 3400) throw new Error('SOS payload exceeds push budget');
  const subscribers = db.collection('sosPushSubscriptions').doc(body.id).collection('subscribers');
  let last;
  while (true) {
    let query = subscribers.orderBy(FieldPath.documentId()).limit(100);
    if (last) query = query.startAfter(last);
    const page = await query.get();
    for (const doc of page.docs) {
      if (doc.id !== event.params.uid && canReceiveSos(doc.data(), body))
        await sendToUser(doc.id, {kind: 'sos', payload: message.payload}, body.expiresAt - Date.now(), body.active ? 'high' : 'normal');
    }
    if (page.size < 100) break;
    last = page.docs.at(-1);
  }
});
