# SOSAppPro: ER Diagram, Schema & Data Dictionary

อ้างอิงโค้ดแอป 0.6.0 / Room schema 3 ณ 9 ตุลาคม 2026 ฐานข้อมูลแยกต่อ workspace ของบัญชี PK คือคีย์จริง; LREF คือการอ้างอิงที่โค้ดดูแล ไม่ใช่ FK constraint ค่า Default ใน Data Dictionary เป็น Kotlin constructor default ไม่ใช่ SQL DEFAULT Boolean เก็บเป็น INTEGER (0/1) และ Long เวลาเก็บเป็น epoch milliseconds เว้นแต่ระบุเป็นอย่างอื่น

## ER Diagram

![โปรไฟล์และ SOS](ER_Room_SOS.svg)

![แชต](ER_Room_Chat.svg)

![Firebase](Schema_Firebase.svg)

## ความสัมพันธ์

| ตาราง | Cardinality | เงื่อนไข | หมายเหตุ |
| --- | --- | --- | --- |
| users → messages | 1 : N (เฉพาะ mine=true) | users.nodeId = messages.originNodeId | SOS ที่รับมาไม่ต้องมีผู้ส่งใน users |
| users → outbox | 1 : 0..1 | type=USER; entityId=localUuid | คีย์ USER:{localUuid} เก็บ revision ล่าสุด |
| messages → outbox | 1 : 0..1 | type=MESSAGE; entityId=id | เฉพาะข้อมูลของตนที่รอ Cloud |
| messages → peer_receipts | 1 : N | messages.id = messageId | revision เป็นรุ่นที่ ACK อ้างถึง ไม่ใช่ FK คู่ id+revision |
| chat_rooms → chat_messages | 1 : N | accountUid + id = accountUid + roomId | ใช้ accountUid เป็นขอบเขตสำเนาในเครื่อง |
| direct_rooms → direct_messages | 1 : N | nodeId = peerNodeId | คู่สนทนาผูกกับ public-key fingerprint |

## users

โปรไฟล์เจ้าของ workspace ปัจจุบัน หนึ่งแถวที่ slot = 1

PK: slot | Index: ไม่มี index เพิ่มนอกเหนือจาก PK

| Field | Kotlin / SQLite | NULL | Key | Default ในแอป | ความหมาย |
| --- | --- | --- | --- | --- | --- |
| slot | Int / INTEGER | ไม่ | PK | 1 | ตำแหน่งโปรไฟล์ในฐานข้อมูล แอปใช้ค่า 1 |
| localUuid | String / TEXT | ไม่ | - | ต้องระบุ | UUID ของโปรไฟล์/อุปกรณ์ภายใน workspace |
| nodeId | String / TEXT | ไม่ | - | ต้องระบุ | SHA-256 fingerprint ของ public key ใช้ระบุตัวตนเครือข่าย |
| displayName | String / TEXT | ไม่ | - | ต้องระบุ | ชื่อที่แสดง 1–40 ตัวอักษร; เป็นค่าว่างเมื่อซ่อนโปรไฟล์ |
| cloudUid | String? / TEXT | ได้ | - | null | Firebase UID ที่ผูกกับโปรไฟล์; NULL เมื่อยังไม่ผูกบัญชี |
| revision | Long / INTEGER | ไม่ | - | 1 | หมายเลขรุ่นของข้อมูล |
| syncedRevision | Long / INTEGER | ไม่ | - | 0 | revision ของโปรไฟล์ที่ Cloud ยืนยันแล้ว |
| rescuer | Boolean / INTEGER | ไม่ | - | false | ผู้ใช้ระบุว่าพร้อมช่วยเหลือ ไม่ใช่สถานะยืนยันเจ้าหน้าที่ |
| deleted | Boolean / INTEGER | ไม่ | - | false | เครื่องหมายซ่อน/ลบแบบ tombstone โดยยังเก็บแถวไว้ |
| createdAt | Long / INTEGER | ไม่ | - | ต้องระบุ | เวลาสร้างจากต้นทาง หน่วย epoch milliseconds |
| updatedAt | Long / INTEGER | ไม่ | - | ต้องระบุ | เวลาแก้ไขล่าสุด หน่วย epoch milliseconds |

## messages

คำขอ SOS ของตนเองและที่รับจากเครื่องอื่น พร้อม revision และสถานะ ACK

PK: id | Index: originNodeId; updatedAt

| Field | Kotlin / SQLite | NULL | Key | Default ในแอป | ความหมาย |
| --- | --- | --- | --- | --- | --- |
| id | String / TEXT | ไม่ | PK | ต้องระบุ | UUID ของคำขอ SOS เดิม ใช้ร่วมกันทุก revision |
| originNodeId | String / TEXT | ไม่ | - | ต้องระบุ | nodeId ของผู้สร้าง SOS ที่ลงลายเซ็น |
| revision | Long / INTEGER | ไม่ | - | ต้องระบุ | หมายเลขรุ่นของข้อมูล |
| payload | String / TEXT | ไม่ | - | ต้องระบุ | JSON ของ SignedSos: body + publicKey + signature รวมข้อความและพิกัด |
| mine | Boolean / INTEGER | ไม่ | - | ต้องระบุ | true เมื่อเป็นข้อความของเจ้าของ workspace นี้ |
| active | Boolean / INTEGER | ไม่ | - | ต้องระบุ | true เมื่อคำขอ SOS ยังเปิดอยู่ |
| deleted | Boolean / INTEGER | ไม่ | - | ต้องระบุ | เครื่องหมายซ่อน/ลบแบบ tombstone โดยยังเก็บแถวไว้ |
| createdAt | Long / INTEGER | ไม่ | - | ต้องระบุ | เวลาสร้างจากต้นทาง หน่วย epoch milliseconds |
| updatedAt | Long / INTEGER | ไม่ | - | ต้องระบุ | เวลาแก้ไขล่าสุด หน่วย epoch milliseconds |
| expiresAt | Long / INTEGER | ไม่ | - | ต้องระบุ | เวลาหมดอายุสำหรับการส่งต่อ หน่วย epoch milliseconds |
| hops | Int / INTEGER | ไม่ | - | ต้องระบุ | จำนวนทอดที่เหลือสำหรับการส่งต่อ SOS (0–8) |
| peerAckRevision | Long / INTEGER | ไม่ | - | 0 | revision ที่ peer ยืนยันการบันทึกแล้ว |
| cloudAckRevision | Long / INTEGER | ไม่ | - | 0 | revision ที่ Cloud ยืนยันการบันทึกแล้ว |

## outbox

คิวซิงก์โปรไฟล์และ SOS ไป Cloud เก็บ revision ล่าสุดต่อรายการ

PK: key | Index: ไม่มี index เพิ่มนอกเหนือจาก PK

| Field | Kotlin / SQLite | NULL | Key | Default ในแอป | ความหมาย |
| --- | --- | --- | --- | --- | --- |
| key | String / TEXT | ไม่ | PK | ต้องระบุ | คีย์คิว: USER:{localUuid} หรือ MESSAGE:{messageId} |
| type | String / TEXT | ไม่ | - | ต้องระบุ | ชนิดรายการ USER หรือ MESSAGE |
| entityId | String / TEXT | ไม่ | LREF | ต้องระบุ | อ้าง users.localUuid เมื่อ USER หรือ messages.id เมื่อ MESSAGE |
| revision | Long / INTEGER | ไม่ | - | ต้องระบุ | หมายเลขรุ่นของข้อมูล |
| state | String / TEXT | ไม่ | - | PENDING | PENDING = รอส่ง/ลองใหม่; BLOCKED = ต้องแก้เงื่อนไขก่อนส่ง |
| attempts | Int / INTEGER | ไม่ | - | 0 | จำนวนครั้งที่บันทึกความล้มเหลวของการซิงก์ เริ่มที่ 0 |
| errorCode | String? / TEXT | ได้ | - | null | รหัสปัญหาล่าสุด เช่น NETWORK, AUTH_REQUIRED; NULL เมื่อไม่มี |

## peer_receipts

หลักฐาน ACK ของแต่ละ peer ต่อ SOS และ revision

PK: messageId + revision + peerId | Index: ไม่มี index เพิ่มนอกเหนือจาก PK

| Field | Kotlin / SQLite | NULL | Key | Default ในแอป | ความหมาย |
| --- | --- | --- | --- | --- | --- |
| messageId | String / TEXT | ไม่ | PK / LREF | ต้องระบุ | id ของ SOS ที่ peer ยืนยัน |
| revision | Long / INTEGER | ไม่ | PK | ต้องระบุ | revision ของ SOS ที่ ACK อ้างถึง อาจเก่ากว่าแถว messages ปัจจุบัน |
| peerId | String / TEXT | ไม่ | PK | ต้องระบุ | รหัส peer ที่ตอบ ACK ใน transport ไม่ใช่ Firebase UID |
| receivedAt | Long / INTEGER | ไม่ | - | ต้องระบุ | เวลาที่เครื่องนี้บันทึกการรับ หน่วย epoch milliseconds |

## chat_rooms

ห้องแชต Cloud ที่เก็บในเครื่อง แยกด้วย accountUid

PK: accountUid + id | Index: ไม่มี index เพิ่มนอกเหนือจาก PK

| Field | Kotlin / SQLite | NULL | Key | Default ในแอป | ความหมาย |
| --- | --- | --- | --- | --- | --- |
| accountUid | String / TEXT | ไม่ | PK | ต้องระบุ | Firebase UID ที่เป็นเจ้าของสำเนาข้อมูลในเครื่อง |
| id | String / TEXT | ไม่ | PK | ต้องระบุ | UUID ห้อง Cloud ตรงกับ Firestore document ID |
| title | String / TEXT | ไม่ | - | ต้องระบุ | ชื่อห้องแชต |
| ownerUid | String / TEXT | ไม่ | - | ต้องระบุ | Firebase UID ของผู้สร้างห้อง |
| memberCount | Int / INTEGER | ไม่ | - | ต้องระบุ | จำนวนสมาชิกห้อง Cloud (1–2) |
| createdAt | Long / INTEGER | ไม่ | - | ต้องระบุ | เวลาสร้างห้องจากเซิร์ฟเวอร์ แปลงเป็น epoch milliseconds |

## chat_messages

ข้อความและไฟล์แนบ Cloud พร้อมสถานะคิวส่งในแถวเดียว

PK: accountUid + id | Index: accountUid, roomId, createdAt

| Field | Kotlin / SQLite | NULL | Key | Default ในแอป | ความหมาย |
| --- | --- | --- | --- | --- | --- |
| accountUid | String / TEXT | ไม่ | PK / LREF | ต้องระบุ | Firebase UID ที่เป็นเจ้าของสำเนาข้อมูลในเครื่อง |
| id | String / TEXT | ไม่ | PK | ต้องระบุ | UUID ข้อความ Cloud ใช้เดิมเมื่อลองส่งซ้ำ |
| roomId | String / TEXT | ไม่ | LREF | ต้องระบุ | id ของห้อง Cloud ภายใต้ accountUid เดียวกัน |
| senderUid | String / TEXT | ไม่ | - | ต้องระบุ | Firebase UID ของผู้ส่งข้อความ |
| senderName | String / TEXT | ไม่ | - | ต้องระบุ | ชื่อผู้ส่ง ณ เวลาส่งข้อความ |
| text | String / TEXT | ไม่ | - | ต้องระบุ | ข้อความแชต ไม่เกิน 2,000 ตัวอักษร; Cloud อาจว่างเมื่อแนบไฟล์ |
| createdAt | Long / INTEGER | ไม่ | - | ต้องระบุ | เวลาสร้างจากต้นทาง หน่วย epoch milliseconds |
| serverAt | Long / INTEGER | ไม่ | - | 0 | เวลาเซิร์ฟเวอร์แปลงเป็น epoch milliseconds; 0 เมื่อยังไม่ยืนยัน |
| fileName | String / TEXT | ไม่ | - | "" | ชื่อไฟล์แนบ; ค่าว่างเมื่อไม่มีไฟล์ |
| mime | String / TEXT | ไม่ | - | "" | MIME type ของไฟล์; ค่าว่างเมื่อไม่มีไฟล์ |
| bytes | Long / INTEGER | ไม่ | - | 0 | ขนาดไฟล์หน่วย byte; 0 เมื่อไม่มีไฟล์ |
| localPath | String / TEXT | ไม่ | - | "" | ที่อยู่ไฟล์ภายในเครื่อง; ค่าว่างเมื่อไม่มีสำเนาไฟล์ |
| storagePath | String / TEXT | ไม่ | - | "" | ที่อยู่ object ใน Cloud Storage; ค่าว่างเมื่อไม่มีไฟล์ |
| state | String / TEXT | ไม่ | - | PENDING | PENDING / SYNCED / FAILED |
| error | String / TEXT | ไม่ | - | "" | ข้อความปัญหาการส่งสำหรับแสดงใน UI; ค่าว่างเมื่อไม่มี |
| seen | Boolean / INTEGER | ไม่ | - | true | สถานะเปิดอ่านบนเครื่องนี้ ไม่ใช่ read receipt ข้ามเครื่อง |

## direct_rooms

ห้องแชตออฟไลน์ ระบุคู่สนทนาด้วย nodeId

PK: nodeId | Index: ไม่มี index เพิ่มนอกเหนือจาก PK

| Field | Kotlin / SQLite | NULL | Key | Default ในแอป | ความหมาย |
| --- | --- | --- | --- | --- | --- |
| nodeId | String / TEXT | ไม่ | PK | ต้องระบุ | fingerprint ของคู่สนทนา เป็นคีย์ห้องแชตออฟไลน์ |
| name | String / TEXT | ไม่ | - | ต้องระบุ | ชื่อที่แสดงของคู่สนทนา |
| updatedAt | Long / INTEGER | ไม่ | - | ต้องระบุ | เวลาแก้ไขล่าสุด หน่วย epoch milliseconds |

## direct_messages

ข้อความแชตออฟไลน์ พร้อมข้อมูลลงลายเซ็นและสถานะส่งถึง

PK: id | Index: peerNodeId, receivedAt

| Field | Kotlin / SQLite | NULL | Key | Default ในแอป | ความหมาย |
| --- | --- | --- | --- | --- | --- |
| id | String / TEXT | ไม่ | PK | ต้องระบุ | UUID ของ MESSAGE packet ใช้กันข้อความซ้ำ |
| peerNodeId | String / TEXT | ไม่ | LREF | ต้องระบุ | nodeId คู่สนทนา อ้าง direct_rooms.nodeId ในเชิงตรรกะ |
| text | String / TEXT | ไม่ | - | ต้องระบุ | ข้อความแชต 1–2,000 ตัวอักษร |
| createdAt | Long / INTEGER | ไม่ | - | ต้องระบุ | เวลาสร้างจากต้นทาง หน่วย epoch milliseconds |
| receivedAt | Long / INTEGER | ไม่ | - | ต้องระบุ | เวลาบันทึกในเครื่อง; ขาออกใช้ createdAt ขาเข้าใช้เวลารับ |
| mine | Boolean / INTEGER | ไม่ | - | ต้องระบุ | true เมื่อเป็นข้อความของเจ้าของ workspace นี้ |
| payload | String / TEXT | ไม่ | - | ต้องระบุ | JSON ของ DirectPacket ที่ลงลายเซ็น: kind + body + publicKey + signature |
| delivered | Boolean / INTEGER | ไม่ | - | false | ข้อความขาออกเป็น true เมื่อ ACK ตรง digest; ขาเข้าตั้ง true เมื่อรับ |
| seen | Boolean / INTEGER | ไม่ | - | true | สถานะเปิดอ่านบนเครื่องนี้ ไม่ใช่ read receipt ข้ามเครื่อง |

## Firestore: devices

`users/{uid}/devices/{localUuid}`

โปรไฟล์อุปกรณ์ที่เจ้าของซิงก์ขึ้น Cloud

| Field | Firestore type | Required | ความหมาย |
| --- | --- | --- | --- |
| localUuid | string | ต้องมี | UUID ต้องตรง document ID |
| ownerUid | string | ต้องมี | Firebase UID ต้องตรง uid ใน path |
| nodeId | string | ต้องมี | fingerprint ของ public key 64 ตัวอักษร hex |
| displayName | string | ต้องมี | ชื่อไม่เกิน 40 ตัวอักษร; ว่างเมื่อ deleted |
| rescuer | boolean | ต้องมี | สถานะพร้อมช่วยเหลือที่ผู้ใช้ระบุ |
| deleted | boolean | ต้องมี | tombstone โปรไฟล์ |
| revision | integer | ต้องมี | รุ่นข้อมูล 1–1,000,000 |
| createdAt | integer | ต้องมี | เวลาสร้าง epoch milliseconds |
| updatedAt | integer | ต้องมี | เวลาแก้ไข epoch milliseconds |
| serverUpdatedAt | timestamp | ต้องมี | เวลาที่เซิร์ฟเวอร์บันทึก ใช้ serverTimestamp |

## Firestore: SOS messages

`users/{uid}/devices/{localUuid}/messages/{id}`

สำเนา SOS ของเจ้าของบัญชี

| Field | Firestore type | Required | ความหมาย |
| --- | --- | --- | --- |
| id | string | ต้องมี | UUID ต้องตรง document ID |
| localUuid | string | ต้องมี | UUID ต้องตรงอุปกรณ์ใน path |
| ownerUid | string | ต้องมี | UID ต้องตรงเจ้าของใน path |
| nodeId | string | ต้องมี | ตัวตนผู้สร้าง SOS ต้องตรง devices.nodeId |
| payload | string | ต้องมี | SignedSos JSON; rules จำกัดความยาวไม่เกิน 12,000 |
| revision | integer | ต้องมี | รุ่นข้อมูล 1–1,000,000 |
| active | boolean | ต้องมี | คำขอยังเปิดอยู่ |
| deleted | boolean | ต้องมี | tombstone; ถ้า true ต้อง active=false |
| createdAt | integer | ต้องมี | เวลาสร้าง epoch milliseconds |
| updatedAt | integer | ต้องมี | เวลาแก้ไข epoch milliseconds |
| serverUpdatedAt | timestamp | ต้องมี | เวลาบันทึกจากเซิร์ฟเวอร์ |

## Firestore: conversations

`conversations/{roomId}`

ห้อง Cloud สำหรับสมาชิก 1–2 บัญชี

| Field | Firestore type | Required | ความหมาย |
| --- | --- | --- | --- |
| ownerUid | string | ต้องมี | Firebase UID ของเจ้าของห้อง |
| memberUids | array<string> | ต้องมี | สมาชิก 1–2 UID ไม่ซ้ำ; ตัวแรกเป็น ownerUid |
| title | string | ต้องมี | ชื่อห้อง 1–60 ตัวอักษร |
| createdAt | timestamp | ต้องมี | เวลาสร้างจากเซิร์ฟเวอร์ |

## Firestore: Cloud chat messages

`conversations/{roomId}/messages/{messageId}`

ข้อความ Cloud ที่แก้ไข/ลบไม่ได้หลังสร้างตาม rules

| Field | Firestore type | Required | ความหมาย |
| --- | --- | --- | --- |
| senderUid | string | ต้องมี | UID ผู้ส่ง ต้องเป็นสมาชิกห้อง |
| senderName | string | ต้องมี | ชื่อผู้ส่ง 1–40 ตัวอักษร |
| text | string | ต้องมี | ข้อความไม่เกิน 2,000; ว่างได้เมื่อมีไฟล์ |
| createdAt | integer | ต้องมี | เวลาจากผู้ส่ง epoch milliseconds |
| serverAt | timestamp | ต้องมี | เวลาบันทึกจากเซิร์ฟเวอร์ |
| fileName | string | ต้องมี | ชื่อไฟล์ไม่เกิน 120; ว่างเมื่อไม่มีไฟล์ |
| mime | string | ต้องมี | image/jpeg, image/png, image/webp, application/pdf, text/plain หรือว่างเมื่อไม่มีไฟล์ |
| bytes | integer | ต้องมี | ไฟล์ 1–10,485,760 bytes; 0 เมื่อไม่มีไฟล์ |
| storagePath | string | ต้องมี | chat/{roomId}/{senderUid}/{messageId}; ว่างเมื่อไม่มีไฟล์ |

## Cloud Storage

Path: `chat/{roomId}/{senderUid}/{messageId}`

| ชื่อ | ชนิด | ความหมาย |
| --- | --- | --- |
| roomId | path segment | UUID ห้อง conversations |
| senderUid | path segment | UID ผู้อัปโหลดและผู้ส่ง |
| messageId | path segment | UUID ข้อความ Cloud |
| size | object metadata | ขนาด 1–10,485,760 bytes |
| contentType | object metadata | image/jpeg, image/png, image/webp, application/pdf, text/plain |

## หมายเหตุ Schema

- Firestore document ID เป็นส่วนของ path; roomId/messageId ของแชตไม่ได้ถูกเพิ่มเป็น field ในเอกสารโดยอัตโนมัติ
- Timestamp ของ Firestore ต่างจาก Long เวลาใน Room: listener แปลงเป็น milliseconds ก่อนเก็บในเครื่อง
- memberUids เป็น array ใน conversations ไม่มีตาราง conversation_members ในโค้ดปัจจุบัน
- payload ของ SOS เก็บข้อความ ชื่อผู้ส่ง พิกัด และลายเซ็นใน JSON ไม่ใช่คอลัมน์แยกใน messages
- ไม่กำหนด VARCHAR(n) ใน SQLite; ข้อจำกัดความยาวตรวจที่โค้ดหรือ Firebase rules

## แหล่งอ้างอิง

- `app/schemas/com.sosapppro.data.SosDatabase/3.json`
- `app/src/main/java/com/sosapppro/data/Database.kt`
- `app/src/main/java/com/sosapppro/chat/ChatDatabase.kt`
- `app/src/main/java/com/sosapppro/chat/DirectDatabase.kt`
- `app/src/main/java/com/sosapppro/cloud/CloudBackend.kt`
- `app/src/main/java/com/sosapppro/chat/ChatService.kt`
- `firestore.rules`
- `storage.rules`
