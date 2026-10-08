# ความพร้อมสำหรับ Chat — 7 ตุลาคม 2026 (Asia/Bangkok)

## ข้อสรุป

เริ่มพัฒนา Chat รุ่นแรกได้ โดยใช้ Room และ Firestore โปรเจกต์เดิม ไม่ต้องสร้างฐาน Cloud ใหม่ แต่โครงสร้างปัจจุบันรองรับ SOS และการอัปโหลดข้อมูลของเจ้าของเท่านั้น ยังไม่มีระบบสนทนาระหว่างผู้ใช้ ควรเริ่มจากฐานข้อมูล/identity/transport แล้วต่อ UI

ขอบเขตแนะนำ: ข้อความตัวอักษรแบบ 1:1 ผูกกับคำขอ SOS หรือคู่สนทนาที่เชื่อมต่อแล้ว บันทึกออฟไลน์ได้ และแสดงสถานะตามหลักฐานจริง ส่วน group chat, รูป/วิดีโอ, typing/online presence และ multi-hop chat ทำภายหลัง

## สิ่งที่ตรวจจริงในรอบนี้

- ตรวจ source ที่ `C:\Users\gtsgr\SOSAppPro` และ schema Room ที่ export ไว้
- อ่าน metadata ของ `sosapp-8a3ef/(default)` ผ่าน Firebase CLI โดยระบุ project ชัดเจน: `STANDARD`, `FIRESTORE_NATIVE`, `asia-southeast1`, realtime updates เปิดใช้งาน
- อ่านชื่อ top-level collections ได้ `users`; ไม่อ่านเนื้อหา SOS/พิกัด/บัญชีรายบุคคล
- อ่าน Rules ที่ deploy แล้ว เทียบกับ `firestore.rules`: ตรงกันหลัง normalize line endings
- Composite indexes ที่ deploy: ไม่มี (`indexes: []`); ไม่ได้หมายความว่าไม่มี single-field indexes อัตโนมัติ
- ไม่แก้ schema, Rules หรือข้อมูลจริงในรอบตรวจนี้ และไม่รันชุดทดสอบใหม่ เพราะยังไม่ได้เปลี่ยนโค้ดแอป
- Firebase MCP ยังเลือก demo alias แม้ตั้ง active project จึงใช้ CLI ที่ระบุ `--project sosapp-8a3ef` สำหรับการยืนยันข้อมูลจริง

## ความพร้อมตามส่วน

| ส่วน | หลักฐานปัจจุบัน | สิ่งที่ต้องทำเพื่อ Chat |
|---|---|---|
| Room | `Database.kt`: version 1; `users`, `messages`, `outbox`, `peer_receipts` | เพิ่มตารางแชตแยกจาก SOS และ Migration 1→2 พร้อมทดสอบข้อมูลเดิม |
| SOS messages | `MessageEntity` decode เป็น `SignedSos`; มี active/revision/TTL | ห้ามนำข้อความสนทนาไปปะปนในตารางนี้ |
| Identity | มี localUuid, nodeId และ cloudUid; Keystore ใช้เซ็น SOS | กำหนดผู้ส่ง/ผู้รับคงที่, identity handshake และการผูก nodeId กับบัญชีที่พิสูจน์ได้ ห้ามใช้ชื่อที่แสดงหรือ Nearby endpoint ID เป็นตัวตนถาวร |
| Outbox | Room transaction + queue; worker รองรับ USER/MESSAGE | เพิ่ม dispatch ชนิด CHAT อย่างชัดเจน หรือแยก chat outbox; worker เดิมยังส่ง Chat ไม่ได้ |
| Cloud | Auth + upload transaction + server ACK ทำงานสำหรับข้อมูลเจ้าของ | เพิ่มการรับข้อความ/listener, เขียนลง Room แบบไม่ซ้ำ, paging/cursor และ reconnect catch-up |
| Rules | อ่าน/เขียนเฉพาะเจ้าของ `users/{uid}/devices/{deviceId}`; path อื่นปฏิเสธ | เพิ่มห้องและสมาชิกที่ตรวจสิทธิ์ได้; ผู้ส่งต้องตรงกับบัญชีที่ login และห้ามแก้ sender/สมาชิกเพื่อยกระดับสิทธิ์ |
| Nearby | `Packet` และ `NearbyRelay` รองรับ SOS/ACK; relay ส่งต่อคำขอ SOS | เพิ่ม CHAT envelope, receiver routing, capability/version negotiation และ ACK จากผู้รับปลายทาง |
| สถานะข้อความ | SOS มี ACK จาก peer/Cloud | แยก queued, cloud-stored, recipient-delivered, read; peer relay ACK ไม่ใช่หลักฐานว่าผู้รับอ่านแล้ว |
| ประวัติ | Cloud ปัจจุบันมี upload แต่ไม่มี download/restore | ต้องกำหนดและทำเส้นทางกู้ประวัติ/รับย้อนหลังสำหรับ Chat โดยเฉพาะ |
| ความเป็นส่วนตัว | กุญแจปัจจุบันใช้ลายเซ็น ไม่ใช่ Chat E2EE | ก่อนส่งแชตส่วนตัวผ่านเครื่องตัวกลาง ต้องออกแบบ key exchange/E2EE; ไม่อ้างว่า Nearby link encryption ครอบคลุมตลอด multi-hop |

## โครงสร้างที่เสนอ (ยังไม่ได้สร้าง)

Room คง `messages` สำหรับ SOS แล้วเพิ่ม:

- `conversations`: conversationId, relatedSosId (nullable), createdAt, lastActivityAt
- `conversation_members`: conversationId + stable identity, การผูก cloudUid ที่ยืนยันแล้ว (nullable สำหรับ offline peer), สถานะสมาชิก
- `chat_messages`: messageId แบบ UUID, conversationId, sender identity, sender sequence, payload/encryption version, createdAt และเวลาที่ server ยืนยันแยกกัน
- `chat_outbox`: messageId + ช่องทาง/ปลายทาง, attempts, nextAttemptAt, state; สร้างใน transaction เดียวกับข้อความ
- `chat_receipts`: messageId + recipient identity + receipt type; ไม่ใช้ Cloud ACK แทน read receipt
- query index ตาม conversationId + ลำดับข้อความ พร้อม messageId เป็นตัวตัดสินเมื่อค่าเวลา/ลำดับเท่ากัน; มี unique key กันการรับซ้ำทั้งจาก Cloud และ Nearby

ตัวอย่างโครงสร้าง Firestore สำหรับผู้ใช้ที่ผูกบัญชีแล้ว:

```text
conversations/{conversationId}
  memberUids, relatedSosId, createdAt, updatedAt
  messages/{messageId}
    senderUid, senderDeviceId, payload, clientCreatedAt, serverCreatedAt
  receipts/{memberUid}
    lastDeliveredMessageId, lastReadMessageId
```

ตัวอย่างนี้เป็นข้อเสนอ ต้องกำหนดการเชิญ/ยอมรับห้องและ identity binding ก่อนเขียน Rules จริง โดยผู้ใช้ offline ที่ยังไม่มี Firebase UID ไม่สามารถได้รับสิทธิ์ Firestore จาก nodeId ที่อ้างเองได้

แยก messages เป็น subcollection ต่อห้องตาม [Firestore data model](https://firebase.google.com/docs/firestore/data-model) ไม่เก็บประวัติทั้งหมดเป็น array ในเอกสารเดียว เพิ่ม composite index เฉพาะ query ที่ใช้จริง เช่น memberUids ARRAY_CONTAINS + updatedAt DESC สำหรับรายชื่อห้อง

## ลำดับงานที่แนะนำ

1. กำหนด identity และเงื่อนไขเปิดห้อง 1:1; ทดสอบ Nearby ส่ง/รับบนมือถือจริง 2 เครื่อง เพื่อยืนยัน transport พื้นฐาน
2. เพิ่ม Room schema v2 + migration + repository + transactional chat outbox และทดสอบ duplicate/ordering ก่อนต่อ transport
3. เพิ่มส่ง/รับข้อความ 1:1 ผ่าน Nearby แบบเชื่อมตรง พร้อมปลายทาง ACK; ออกแบบ envelope/version ให้แอปรุ่นเก่าไม่รับข้อความผิดประเภท
4. เพิ่ม Cloud conversations + membership Rules + listener → Room + recovery และทดสอบสองบัญชีใน Emulator รวมถึงบัญชีที่ไม่ใช่สมาชิก
5. ต่อ UI รายชื่อห้อง/หน้าสนทนากับ Room Flow และทดสอบ offline/reconnect/restart; จึงขยายไป receipt, notification และ multi-hop ตามลำดับ

Migration ต้องรักษา localUuid, profile, SOS, outbox และ receipts เดิม และไม่ใช้ destructive fallback ดู [Room database migration](https://developer.android.com/training/data-storage/room/migrating-db-versions)

## เกณฑ์ก่อนถือว่ารุ่น Chat แรกสำเร็จ

- อัปเกรดจากฐาน v1 ที่มีข้อมูลแล้ว ข้อมูล SOS/บัญชี/งานค้างยังครบ
- A ส่งข้อความ → ปิด/เปิดแอป → ข้อความยังอยู่; B ตอบกลับและประวัติไม่ซ้ำ
- ข้อความเดียวกันมาทาง Nearby และ Cloud ต้องเกิดเพียงแถวเดียว
- ออฟไลน์/ตัดการเชื่อมต่อ/ส่งซ้ำ/ลำดับสลับ ไม่ทำให้ข้อความสูญหายหรือแสดง Delivered ก่อนผู้รับยืนยัน
- ผู้ที่ไม่ใช่สมาชิกอ่าน/เขียนไม่ได้ สมาชิกปลอม sender หรือเพิ่มสมาชิกเองไม่ได้
- มือถือจริงอย่างน้อย 2 เครื่องสำหรับ direct Nearby; 3 เครื่องหากต้องการอ้าง multi-hop A→B→C
- UI แสดง cloud-stored, delivered และ read ตามหลักฐานคนละประเภท และ SOS ต้องยังส่งได้เมื่อคิว Chat หนาแน่น

ผล UI 3 tests และ unit 5 tests จากรอบก่อนยืนยันฟังก์ชัน SOS เดิม ไม่ใช่หลักฐานว่าระบบ Chat พร้อมแล้ว
