# การออกแบบที่นำไปเขียนโค้ด

## ประเมินข้อเสนอ

แนวทาง Local UUID → ผูก Firebase UID และ UI → Room → Outbox → Cloud เหมาะกับงานนี้ ใช้ local identity แทนการเรียก Firebase anonymous sign-in ตอนออฟไลน์ เพราะการสมัคร Firebase ครั้งแรกต้องติดต่อ server ส่วน Nearby Connections ใช้สำหรับเชื่อมอุปกรณ์และสร้าง store-and-forward ที่ชั้นแอป

ปรับข้อเสนอ 5 จุด:

1. ไม่ใช้ `REPLACE` ทับ messages: version เก่าหรือข้อมูลจาก peer อาจล้าง ACK/ทับการแก้ไข ใช้ transaction + revision + ตรวจ origin/signature; outbox ใช้ upsert เพราะต้องแทนงานเดิมด้วย revision ล่าสุด
2. แยก `localUuid`, `Firebase UID`, `nodeId` (SHA-256 ของ public key); UUID ไม่ใช่ credential และไม่ใช้เป็นหลักฐานสิทธิ์บน Cloud
3. `Sent` ต้องได้ application ACK หลัง Room commit ที่ปลายทาง ไม่ใช่แค่ Nearby ส่ง bytes สำเร็จ; `Synced` ต้องผ่าน Firestore server transaction ข้อมูลมี ACK แยก peer/cloud จึงซิงก์ Cloud ได้แม้ไม่เคยเจอ peer
4. ไม่ลบ SOS ทุก 7 วันโดยอัตโนมัติ เพราะคำขอที่ยัง active/unsynced จะสูญหาย และคำยกเลิกที่ถูกลบอาจทำให้ข้อความเก่ากลับมา; TTL 24 ชั่วโมงใช้หยุดการส่งต่อ ไม่ลบจากฐานข้อมูล; มีนโยบาย cleanup สำหรับอนาคตแต่ยังไม่เปิด destructive cleanup
5. WorkManager exponential เริ่ม 1 นาที แต่ไม่รับประกันตรง 1/2/4 นาที เพราะ OS/Doze/network constraints; permission/auth/conflict เป็น BLOCKED ให้แก้ไข ไม่ retry วนแบบ network failure

## Local schema (Room version 1)

| Table | Key / fields สำคัญ | หน้าที่ |
|---|---|---|
| users | slot=1, localUuid, nodeId, cloudUid?, displayName, rescuer, deleted, revision, syncedRevision, timestamps | โปรไฟล์อุปกรณ์เดียวและ binding |
| messages | id, originNodeId, revision, signed payload, mine, active, deleted, hops, expiresAt, peerAckRevision, cloudAckRevision | SOS ของตนและที่รับมา; immutable incident ID |
| outbox | key=`USER:uuid` หรือ `MESSAGE:id`, entityId, revision, state, attempts, errorCode | งานซิงก์ที่อยู่รอดหลังปิดแอป |
| peer_receipts | messageId + revision + peerId, receivedAt | ป้องกันส่งซ้ำให้ peer ที่ยืนยันแล้ว |

ทุกการแก้ข้อมูลของเจ้าของเพิ่ม revision และ enqueue ใน Room transaction เดียว UI อ่าน Room Flow เสมอ ACK revision เก่าจะไม่ล้างงานหรือสถานะของ revision ใหม่

ไฟล์ schema ที่ export: `app/schemas/com.sosapppro.data.SosDatabase/1.json` ยังไม่มีการใช้ destructive migration หาก schema เปลี่ยนต้องเพิ่ม migration และทดสอบ

## Cloud schema (Firestore Standard / Emulator)

```text
users/{firebaseUid}/devices/{localUuid}
  ownerUid, localUuid, nodeId, displayName, rescuer, deleted
  revision, createdAt, updatedAt, serverUpdatedAt

users/{firebaseUid}/devices/{localUuid}/messages/{messageId}
  ownerUid, localUuid, nodeId, id, payload (signed JSON)
  revision, active, deleted, createdAt, updatedAt, serverUpdatedAt
```

ใช้พื้นที่ส่วนตัวของ UID: owner-only read/write, schema allowlist/type/size, immutable identity, monotonic revision, ห้าม hard delete; messages ต้องมี device document ของเจ้าของก่อน ไม่เก็บ `pending/sent/synced` เป็นสภาวะร่วมบน server เพราะแต่ละเครื่องรับ/ส่งคนละเวลา

Rules ตรวจ metadata และสิทธิ์ แต่ไม่สามารถตรวจ ECDSA ภายใน JSON ได้ Cloud ในรอบนี้จึงเป็น private backup ไม่ใช่แหล่งประกาศเหตุสาธารณะที่เชื่อถือได้ ต้องเพิ่ม server verification หากสร้าง rescue dashboard หรือให้ relay upload ข้ามเจ้าของ

## Flow และ conflict

```mermaid
flowchart LR
  UI[Compose UI] --> TX[Room transaction]
  TX --> DB[(User / SOS)]
  TX --> O[(Outbox)]
  DB --> UI
  DB --> R[Nearby relay]
  R --> P[Peer Room commit]
  P --> A[ACK id + revision + digest]
  A --> DB
  O --> W[WorkManager]
  W --> F[Firestore server transaction]
  F --> C[Conditional revision ACK]
  C --> TX
```

Cloud transaction อ่าน revision จาก server: ต่ำกว่า local → set; เท่ากันและทุก field ตรง → idempotent success; เท่ากันแต่ payload ต่างหรือสูงกว่า local → conflict ไม่ทับ server แล้วแจ้งคิวติดขัด

สร้าง/แก้/ปิด SOS ลงลายเซ็น ECDSA P-256 ด้วย Android Keystore ผู้รับตรวจ fingerprint, signature, schema, TTL และ revision ก่อนบันทึก แต่ละ hop ลด hops จาก 8 ไป 0; ACK ผูก messageId/revision/digest และยอมรับจาก endpoint ที่กำลังเชื่อมต่อและมีงานส่งจริงเท่านั้น; ไม่มี ACK ภายใน 30 วินาทีจะลองใหม่ ข้อมูลยังคงอยู่ใน Room

Nearby ต้องให้ผู้ใช้ตรวจรหัสคู่และยอมรับการเชื่อมต่อทั้งสองฝั่ง บริการ foreground มี notification และปุ่มหยุด ไม่เปิดใหม่หลัง reboot โดยพลการ; รุ่นแรกไม่มี route discovery สำหรับแชตส่วนตัว

## Error handling

| เหตุการณ์ | พฤติกรรม |
|---|---|
| Room write/storage full | transaction rollback; Snackbar ว่ายังบันทึกไม่สำเร็จ ไม่มี success ปลอม |
| ไม่มีพิกัดหรือไม่อนุญาต GPS | บันทึก SOS ไม่มีพิกัดได้; พิกัดเก่าแสดงเวลาพร้อม accuracy |
| Nearby หลุด/transfer failed/no ACK | เก็บข้อมูลและรอ retry/reconnect; ACK เก่าไม่เลื่อนสถานะ revision ใหม่ |
| ไม่มีบัญชี Cloud | เก็บ outbox เงียบ ๆ ไม่มี auth retry loop |
| Network/timeout | PENDING + WorkManager exponential retry |
| Auth/permission/conflict | BLOCKED + ข้อความที่หน้าคิว; ผู้ใช้แก้แล้วกด retry |
| แอปถูกปิดระหว่าง cloud write/ACK | รอบถัดไปเปรียบเทียบ payload+revision และ ack แบบ idempotent |

ควรพัฒนาต่อ: ViewModel/SavedStateHandle สำหรับ draft ระหว่าง rotation, encrypted local storage ตาม threat model, key recovery, rate limits ต่อ peer, pagination และ retention/tombstone compaction, foreground power tests และ migration tests เมื่อเพิ่ม schema

## เอกสารอ้างอิงทางการ

- [Nearby Android setup/permissions](https://developers.google.com/nearby/connections/android/get-started)
- [Firebase Auth Google Sign-In Android](https://firebase.google.com/docs/auth/android/google-signin)
- [Android Credential Manager](https://developer.android.com/identity/sign-in/credential-manager-siwg-implementation)
- [Firebase Android release notes](https://firebase.google.com/support/release-notes/android)
- [WorkManager retry/backoff](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work)
