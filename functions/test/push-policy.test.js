const { test } = require('node:test');
const assert = require('node:assert/strict');
const { generateKeyPairSync, createHash, sign } = require('node:crypto');
const { verifiedBody, verifiedSos, canReceiveSos, chatRecipients, preview } = require('../push-policy');
const pair = generateKeyPairSync('ec', {namedCurve: 'prime256v1'});
const key = pair.publicKey.export({format: 'der', type: 'spki'});
const nodeId = createHash('sha256').update(key).digest('hex');
const make = (extra = {}) => {
  const body = JSON.stringify({protocol: 1, id: 'incident', originNodeId: nodeId, localUuid: 'device',
    authorName: 'สมชาย', text: 'ช่วยด้วย "{x}"', revision: 1, createdAt: 10, updatedAt: 10,
    expiresAt: 10000, active: true, deleted: false, latitude: null, longitude: null, accuracy: null, capturedAt: null, ...extra});
  return {body, publicKey: key.toString('base64'), signature: sign('sha256', Buffer.from(body), pair.privateKey).toString('base64')};
};
test('chat recipients exclude sender, outsiders and duplicates', () => {
  assert.deepEqual(chatRecipients({memberUids: ['alice', 'bob', 'bob']}, 'alice'), ['bob']);
  assert.deepEqual(chatRecipients({memberUids: ['alice', 'bob']}, 'eve'), []);
  assert.deepEqual(chatRecipients(null, 'alice'), []);
});
test('signed SOS proof permits only the same incident and author', () => {
  const proof = make();
  const current = {...JSON.parse(proof.body), revision: 2};
  assert.ok(canReceiveSos(proof, current));
  for (const mutation of [{id: 'another'}, {originNodeId: '0'.repeat(64)}, {createdAt: 11}, {localUuid: 'other'}, {revision: 0}])
    assert.equal(canReceiveSos(proof, {...current, ...mutation}), false);
  assert.equal(canReceiveSos(make({active: false}), current), false);
});
test('forged, altered, malformed signatures cannot subscribe', () => {
  const proof = make();
  assert.equal(verifiedBody({...proof, body: proof.body.replace('incident', 'private')}), null);
  assert.equal(verifiedBody({...proof, signature: 'AAAA'}), null);
  assert.equal(verifiedBody({...proof, publicKey: 'garbage'}), null);
  assert.equal(verifiedBody({}), null);
});
test('Kotlin JSON floating point bytes and escaped braces survive extraction', () => {
  const proof = make();
  proof.body = proof.body.replace('"accuracy":null', '"accuracy":1.0');
  proof.signature = sign('sha256', Buffer.from(proof.body), pair.privateKey).toString('base64');
  const payload = `{"body":${proof.body},"publicKey":"${proof.publicKey}","signature":"${proof.signature}"}`;
  assert.equal(verifiedSos(payload)?.accuracy, 1);
  assert.equal(verifiedSos(payload.replace('1.0', '1')), null);
  assert.equal(verifiedSos('{broken'), null);
});
test('UTF-8 previews fit FCM budget without splitting Thai or emoji', () => {
  for (const text of ['ก'.repeat(2000), '🆘'.repeat(2000), 'a'.repeat(2000)]) {
    const value = preview(text);
    assert.ok(Buffer.byteLength(value) <= 1403);
    assert.ok(value.endsWith('…'));
    assert.equal(value.includes('\uFFFD'), false);
  }
});
