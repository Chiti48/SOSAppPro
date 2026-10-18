const { createHash, createPublicKey, verify } = require('node:crypto');

// Preserve Kotlin's signed JSON bytes, including 1.0 vs 1 and escaped strings.
function signedBodyBytes(payload) {
  const marker = /"body"\s*:\s*\{/.exec(payload);
  if (!marker) throw new Error('Missing body');
  const start = marker.index + marker[0].length - 1;
  let depth = 0, quoted = false, escaped = false;
  for (let i = start; i < payload.length; i++) {
    const c = payload[i];
    if (quoted) {
      if (escaped) escaped = false;
      else if (c === '\\') escaped = true;
      else if (c === '"') quoted = false;
    } else if (c === '"') quoted = true;
    else if (c === '{') depth++;
    else if (c === '}' && --depth === 0) return payload.slice(start, i + 1);
  }
  throw new Error('Invalid body');
}

function verifiedBody(proof) {
  try {
    if (typeof proof.body !== 'string' || proof.body.length > 12000 ||
        typeof proof.publicKey !== 'string' || proof.publicKey.length > 512 ||
        typeof proof.signature !== 'string' || proof.signature.length > 256) return null;
    const body = JSON.parse(proof.body);
    const key = Buffer.from(proof.publicKey, 'base64');
    if (createHash('sha256').update(key).digest('hex') !== body.originNodeId) return null;
    if (!verify('sha256', Buffer.from(proof.body), createPublicKey({key, type: 'spki', format: 'der'}),
      Buffer.from(proof.signature, 'base64'))) return null;
    return body;
  } catch { return null; }
}

function verifiedSos(payload) {
  try {
    const signed = JSON.parse(payload);
    const rawBody = signedBodyBytes(payload);
    const body = verifiedBody({...signed, body: rawBody});
    // Reject unusual payloads with duplicate top-level body keys.
    return body && JSON.stringify(body) === JSON.stringify(signed.body) ? body : null;
  } catch { return null; }
}

function canReceiveSos(proof, current) {
  const old = verifiedBody(proof);
  return !!old && old.protocol === 1 && old.active && !old.deleted &&
    old.id === current.id && old.originNodeId === current.originNodeId &&
    old.localUuid === current.localUuid && old.createdAt === current.createdAt &&
    old.revision <= current.revision;
}

function chatRecipients(room, senderUid) {
  if (!Array.isArray(room?.memberUids) || !room.memberUids.includes(senderUid)) return [];
  return [...new Set(room.memberUids)].filter(uid => typeof uid === 'string' && uid !== senderUid);
}

function preview(text, maxBytes = 1400) {
  let result = '', size = 0;
  for (const c of String(text || '')) {
    size += Buffer.byteLength(c);
    if (size > maxBytes) return result + '…';
    result += c;
  }
  return result;
}

module.exports = { signedBodyBytes, verifiedBody, verifiedSos, canReceiveSos, chatRecipients, preview };
