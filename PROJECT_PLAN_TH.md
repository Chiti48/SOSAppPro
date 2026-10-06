# SOSAppPro — แผนก่อนพัฒนา Android

วันที่: 30 กันยายน 2026 · สถานะ: ข้อเสนอออกแบบ ยังไม่ได้สร้างหรือทดสอบแอปจริง

## 1. ปัญหาและผู้ใช้เป้าหมาย

เมื่อเครือข่ายมือถือและอินเทอร์เน็ตล่ม ผู้ประสบภัยส่งตำแหน่งหรือขอความช่วยเหลือไม่ได้ ส่วนผู้ช่วยเหลือไม่ทราบว่าใครต้องการความช่วยเหลือและข้อมูลล่าสุดเมื่อใด แอปนี้ให้โทรศัพท์เก็บและส่งต่อข้อความเมื่อพบเครื่องอื่น แม้เส้นทางถึงผู้รับยังไม่ต่อเนื่อง

| ผู้ใช้ | งานหลัก | สิ่งที่ต้องเห็นชัด |
|---|---|---|
| ผู้ประสบภัย | เปิด SOS ส่งพิกัดและข้อความสั้น | บันทึกแล้วหรือยัง ส่งไปถึงไหน พิกัดเก่าแค่ไหน |
| ประชาชน/อาสาสมัคร | สนทนาและช่วยส่งต่อ | การเข้าร่วมเครือข่าย แบตเตอรี่ พื้นที่คิว |
| เจ้าหน้าที่กู้ภัย | ประกาศพร้อมช่วยเหลือ ดู SOS และตอบกลับ | ความสดของข้อมูล การยืนยันตัวตน การตอบรับจากปลายทาง |

ข้อสมมติเริ่มต้น: Android เท่านั้น, ภาษาไทยเป็นหลักและเตรียม string resources สำหรับอังกฤษ, เสนอ minSdk 26 (ต้องทบทวนกับมือถือที่มีจริง), เครื่องรุ่นแรกมี Google Play services ที่รองรับ Nearby, ติดตั้งแอปไว้ก่อนเกิดเหตุ และผู้ใช้เปิด Bluetooth/Wi-Fi กับสิทธิ์ที่จำเป็น

## 2. เครื่องมือที่เสนอ

| ส่วน | เครื่องมือ | เหตุผล/ขอบเขต |
|---|---|---|
| พัฒนาและ build | Android Studio, Kotlin, Gradle Kotlin DSL, Git | เข้าถึง Android connectivity, permissions และ lifecycle โดยตรง |
| UI | Jetpack Compose + Material 3 + Navigation Compose | จัดการหน้าจอจากสถานะและรองรับ accessibility |
| โครงสร้าง | MVVM, Repository, Coroutines/Flow, Hilt | UI อ่านสถานะจาก DB และแยก transport เพื่อทดสอบ |
| ฐานข้อมูล | Room (SQLite); DataStore สำหรับค่าตั้งต้น | Room เป็นแหล่งข้อมูลหลักของ UI; outbox บันทึกถาวร |
| D2D รุ่นแรก | Nearby Connections, P2P_CLUSTER | ค้นหาและเชื่อมต่อหลายเครื่องในระยะ พร้อม payload ข้อความและไฟล์ |
| ส่งต่อหลายทอด | RelayEngine ที่พัฒนาเอง | duplicate suppression, ACK, priority, expiry, hop limit, retry |
| พิกัด | Android LocationManager/GNSS | ไม่ต้องเรียก geocoding ออนไลน์เพื่อส่ง latitude/longitude |
| ทำงานขณะใช้งานเครือข่าย | Foreground service ที่เริ่มจากการกระทำผู้ใช้ | มี notification และปุ่มหยุด; ทบทวน service type ตามงานจริง/target SDK |
| Cloud sync | WorkManager + network constraints + retry | ส่ง outbox เมื่อระบบอนุญาตและปลายทาง Cloud เข้าถึงได้ |
| Cloud รุ่นแรก | Firebase Auth, Firestore, Cloud Storage, Cloud Functions ingest endpoint | ผูกบัญชีเมื่อออนไลน์ เก็บ metadata/ไฟล์ และคืน server receipt; ยังไม่ provision |
| ความปลอดภัย | Android Keystore + ไลบรารีเข้ารหัสที่ผ่านการตรวจสอบ | เก็บกุญแจอุปกรณ์ ลงลายเซ็น envelope; ออกแบบ E2EE แยกจาก transport |
| ตรวจสอบ | JUnit, coroutine test, Room instrumented tests, Compose UI tests, ADB/Logcat | ทดสอบตรรกะด้วย fake transport และทดสอบวิทยุด้วยมือถือจริง |

Android แนะนำ Compose และโครงสร้างแยก UI/data layer: [Architecture recommendations](https://developer.android.com/topic/architecture/recommendations), [Offline-first](https://developer.android.com/topic/architecture/data-layer/offline-first).

Nearby ใช้ Bluetooth/BLE/Wi-Fi ภายในและรองรับการสื่อสารโดยไม่มีอินเทอร์เน็ต แต่ Cluster เป็น topology การเชื่อมต่อระยะใกล้ ไม่ใช่สัญญาว่าข้อมูลจะวิ่งหลายทอดให้อัตโนมัติ จึงออกแบบ routing/store-and-forward ที่ระดับแอป: [Overview](https://developers.google.com/nearby/connections/overview), [Strategies](https://developers.google.com/nearby/connections/strategies).

Wi-Fi Direct และ BLE native เป็นทางเลือกผ่าน Transport interface หากต้องรองรับเครื่องไม่มี Google Play services แต่เป็นงานเพิ่มที่ต้องพิสูจน์แยก ไม่ถือว่าเป็น fallback ที่ใช้งานได้แล้ว รุ่นแรกไม่ผสม transport หลายแบบพร้อมกัน และไม่ใช้ BLE เป็นช่องทางหลักสำหรับวิดีโอ

## 3. ขอบเขตที่ต้องตีความให้ตรงกัน

- **Offline registration:** สร้างโปรไฟล์ในเครื่องพร้อม local user ID และ key pair ได้ตั้งแต่เปิดครั้งแรก ไม่บังคับ email/OTP หรือ Cloud login ก่อน SOS; เมื่อออนไลน์จึงสร้าง/ผูกบัญชี Cloud โดยรักษา local ID เดิม การยืนยัน email/เบอร์โทรทำออฟไลน์ไม่ได้
- **Multi-hop:** A → B → C ต้องมีทั้งเส้นทางไปและเส้นทางตอบกลับ หรือรอให้เครื่องเคลื่อนที่กลับมาพบกัน จึงอาจเป็นการสนทนาแบบหน่วงเวลา ไม่รับประกัน real time
- **ระยะ 50 เมตร:** เป็นสถานการณ์ทดสอบ ไม่ใช่ระยะรับประกัน; สิ่งกีดขวาง รุ่นมือถือ และสภาพวิทยุมีผล
- **GPS:** ส่ง SOS ได้ทันทีแม้ยังหาตำแหน่งไม่ได้ แนบตำแหน่งล่าสุดพร้อมเวลา/accuracy หรือ “ยังไม่มีพิกัด” และให้เพิ่มจุดสังเกต ห้ามแสดงตำแหน่งเก่าว่าเป็นตำแหน่งปัจจุบัน
- **Maps:** รุ่นแรกเน้นรายชื่อ พิกัด เวลา และข้อความ ไม่พึ่ง online map; แผนที่ออฟไลน์ที่ดาวน์โหลดล่วงหน้าเป็นระยะต่อไป
- **กู้ภัยสีน้ำเงิน:** บอกว่าเปิดโหมดช่วยเหลือ ไม่เท่ากับยืนยันว่าเป็นเจ้าหน้าที่ แสดง “ประกาศตนเอง” จนกว่าจะมีหลักฐานที่ตรวจสอบได้ เช่น credential ลงนามและเก็บ public trust key ไว้ก่อนออฟไลน์
- **เบื้องหลัง:** ไม่รับประกันการ relay เมื่อผู้ใช้ force-stop หรือระบบปิด process; คิวต้องคงอยู่และกลับมาทำต่อได้เมื่อแอปกลับมาทำงาน

Foreground services มีชนิดและเงื่อนไข permission ตาม Android version ต้องทดสอบกับ target SDK จริง: [Service types](https://developer.android.com/develop/background-work/services/fgs/service-types). WorkManager เหมาะกับงานคงทน แต่ไม่รับประกันเริ่มทันทีที่อินเทอร์เน็ตกลับมา: [Persistent work](https://developer.android.com/develop/background-work/background-tasks/persistent).

## 4. โฟลว์หลัก

### เริ่มใช้งานครั้งแรก

เปิดแอป → ตั้งชื่อ/สร้างโปรไฟล์ในเครื่อง → อธิบายข้อมูลที่จะเผยแพร่ → ขอสิทธิ์ Nearby และตำแหน่งตามจังหวะใช้งาน → เปิดหน้าเครือข่าย

กรณีเร่งด่วนเลือก “ใช้ชื่อชั่วคราว” ได้ หากปฏิเสธสิทธิ์ยังอ่านข้อมูลเดิม/บันทึกข้อความได้ แต่ต้องเห็นชัดว่าเครื่องยังค้นหาเพื่อนหรือส่งตำแหน่งไม่ได้

### ส่ง SOS

หน้าเครือข่าย → เปิดหน้า SOS → ข้อความสั้น + ตำแหน่งล่าสุด → เปิดสวิตช์ SOS → transaction บันทึก incident และ outbox → Pending → พบ B → B บันทึกและส่ง ACK → Sent → B relay ให้ C → C แตะผู้ประสบภัยสีแดงเพื่อคุย → ACK จาก C วิ่งกลับเมื่อมีเส้นทาง

ปิดสวิตช์ → สร้าง SOS_CANCEL ที่อ้าง incidentId และ revision ใหม่ → ส่งต่อด้วย priority สูง → ผู้รับแสดง “ยกเลิก SOS” เมื่อได้รับ รุ่นเก่าที่เดินทางมาทีหลังต้องไม่เปิด incident กลับขึ้นมาเอง การปิดจากต้นทางไม่ได้ลบข้อมูลทุกเครื่องทันที

### เปิดโหมดกู้ภัย

หน้าเครือข่าย → เปิดสวิตช์โหมดกู้ภัย → ประกาศสถานะสีน้ำเงินพร้อมเวลาล่าสุดและระดับการยืนยัน → เลือกรายการ SOS → เข้าห้องแชต → ตอบรับ/สนทนา เมื่อผู้กู้ภัยเปิด SOS ของตนเอง ให้ SOS สีแดงมีลำดับสูงกว่า

### ส่งข้อความ/รูป/วิดีโอ

เลือกบุคคลหรือ SOS → พิมพ์/แนบสื่อ → บันทึก message และ outbox → ส่ง metadata ก่อน → ส่งไฟล์เป็นส่วนที่ตรวจ checksum ได้ → ACK เมื่อผู้รับใกล้เคียงบันทึกครบ → retry เฉพาะส่วนที่ขาดเมื่อกลับมาเชื่อมต่อ

ข้อความ SOS/ตำแหน่ง/ยกเลิก > ACK และข้อความแชต > รูป > วิดีโอ มี quota และ backpressure; สื่อใหญ่ต้องไม่ทำให้ SOS ค้าง รุ่นแรกเสนอรูปหลังย่อไม่เกิน 1 MB และวิดีโอไม่เกิน 10 MB/15 วินาทีเป็นค่าเริ่มต้นทดลอง แจ้งก่อนย่อหรือเกินขนาด ปรับจากผลทดสอบ ไม่ถือว่าเป็นข้อจำกัดของ SDK

### คืนสู่ Cloud

พบเครือข่าย → enqueue งาน sync → ตรวจ auth และ server reachability → อัปโหลด blob ที่ยังขาด → ส่ง envelope แบบ idempotent → server ยืนยัน durable commit → บันทึก receipt ใน Room → Synced

ถ้า B เป็นผู้เอาข้อมูลของ A ขึ้น Cloud ให้ B ส่ง envelope ต้นฉบับพร้อมลายเซ็นและตัวตนของ uploader แยกกัน ผ่าน ingest endpoint ที่ตรวจสิทธิ์/ลายเซ็น ไม่เขียนปลอมเป็นบัญชี A; server receipt ถูก relay กลับ A และ A จะแสดง Synced ต่อเมื่อได้รับ receipt ที่ตรวจสอบได้

## 5. นิยามสถานะ

| สถานะตาม requirement | เงื่อนไขที่ตรวจสอบได้ | ข้อความให้ผู้ใช้ |
|---|---|---|
| Pending | บันทึกใน Room แล้ว แต่ยังไม่มี ACK การบันทึกจาก peer | “รอส่ง • กำลังค้นหาเครื่องใกล้เคียง” |
| Sent | peer อย่างน้อยหนึ่งเครื่องยืนยันว่าเก็บ envelope/ไฟล์ที่จำเป็นครบแล้ว | “ส่งถึงเครื่องใกล้เคียงแล้ว • ยังไม่ยืนยันถึงผู้รับ” |
| Synced | มี server receipt หลังข้อมูลและไฟล์ที่จำเป็นบันทึกสำเร็จ | “สำรองขึ้น Cloud แล้ว” |

เก็บอย่างน้อย 3 มิติแยกกัน: peerTransferStatus, recipientDeliveryStatus, cloudSyncStatus เพราะ Cloud อาจรับก่อนพบ peer และ peer รับแล้วแต่ Cloud ยังล้มเหลวได้ แสดง badge D2D กับ Cloud แยกกัน ไม่ใช้ enum เดียวที่บังคับ Pending → Sent → Synced ทุกกรณี

“ผู้รับได้รับแล้ว” ต้องอาศัย destination ACK; “อ่านแล้ว” ต้องอาศัย read receipt และเป็นฟีเจอร์เสริม ทั้งสองอย่างอนุมานจาก Sent หรือ Synced ไม่ได้ เพิ่มสถานะย่อย retrying, failed, expired, canceled และสาเหตุที่แก้ได้ โดยคงข้อมูลที่บันทึกไว้

## 6. Wireframe 5 หน้าจอ

### 1 — โปรไฟล์และเริ่มใช้งาน

ชื่อแอป → “สื่อสารเมื่อไม่มีอินเทอร์เน็ต” → ชื่อที่แสดง → ใช้ชื่อชั่วคราว → สถานะสิทธิ์ Nearby/ตำแหน่ง → เริ่มใช้งาน → ผูกบัญชี Cloud ภายหลัง

กลับมาหน้านี้เพื่อแก้ชื่อ/รูป/บัญชีได้ การขอสิทธิ์เป็น system dialog และจัดคำอธิบายก่อนเรียก dialog

### 2 — เครือข่ายใกล้ฉัน

แถบสถานะ “ไม่มีอินเทอร์เน็ต • เชื่อมต่อ 2 เครื่อง” → ปุ่มขอความช่วยเหลือ → สวิตช์โหมดกู้ภัย → รายการ SOS สีแดงก่อน ตามด้วยผู้ช่วยเหลือสีน้ำเงินและผู้ใช้ทั่วไป → แถบล่าง เครือข่าย / แชต / คิว / โปรไฟล์

แยก “เชื่อมต่อโดยตรง” กับ “พบผ่านการส่งต่อ” ไม่อ้างว่าทุกคนอยู่ใกล้จริง ไม่ใช้ RSSI แสดงระยะเมตรที่แม่นยำ และไม่จัดลำดับความรุนแรงทางการแพทย์อัตโนมัติ

### 3 — SOS ของฉัน

สวิตช์เปิด/ปิด → ข้อความช่วยเหลือ → พิกัด เวลา accuracy หรือไม่มีพิกัด → ข้อมูลที่จะเผยแพร่ → สถานะคิว/ปลายทาง → ปิด SOS เมื่อไม่ต้องการความช่วยเหลือ

เมื่อไม่มี peer ให้บอก “บันทึกแล้ว รอส่ง” ไม่ใช้ข้อความ “แจ้งเจ้าหน้าที่แล้ว” สวิตช์กดครั้งเดียวพร้อม feedback; ไม่บังคับกรอกฟอร์มยาวหรือรอ GPS

### 4 — สนทนา

ชื่อและบทบาทคู่สนทนา → เส้นทางตรง/ผ่านเครื่องอื่น + เวลาพบล่าสุด → ข้อความ/รูป/วิดีโอพร้อมสถานะแต่ละรายการ → ปุ่มส่งพิกัด → ช่องพิมพ์ + แนบสื่อ + ส่ง

รายการผู้สนทนาอยู่ใน route ของฟีเจอร์แชตเดียวกัน แตะ SOS สีแดงหรือผู้ช่วยเหลือสีน้ำเงินเพื่อเปิดห้องนั้นได้ทันที

### 5 — คิวและการซิงก์

สถานะอินเทอร์เน็ต → จำนวนที่รอ/ส่งต่อ/สำรอง → รายการพร้อม badge D2D และ Cloud แยกกัน → รายละเอียด retry/failure → ปุ่มลองอีกครั้งเมื่อทำได้ → เวลาสำรองล่าสุด

หน้าจอจำลองในบทสนทนาใช้ข้อมูลสมมติทั้งหมด ไม่ส่ง SOS จริง ไม่ใช่ผลทดสอบ Android

## 7. ธีมและรูปลักษณ์

แนวทาง “อ่านเร็ว ใช้มือเดียว เห็นสถานะจริง” ใช้ Material 3 พื้นหลังเรียบและโครงสร้างคงที่ รองรับ Light/Dark, ฟอนต์ระบบที่แสดงไทยได้ครบ และไม่ดาวน์โหลดฟอนต์ตอนใช้งาน

| บทบาทสี | Light | Dark | ต้องแสดงร่วมกับ |
|---|---|---|---|
| SOS | #B91C1C | #FCA5A5 | ไอคอนเตือน + “ต้องการความช่วยเหลือ” |
| ผู้ช่วยเหลือ | #1D4ED8 | #93C5FD | ไอคอนช่วยเหลือ + ระดับการยืนยัน |
| รอส่ง | #92400E | #FCD34D | นาฬิกา + “Pending / รอส่ง” |
| Cloud สำเร็จ | #166534 | #86EFAC | เมฆพร้อมเครื่องหมายถูก + “Synced” |
| พื้นหลัง/ตัวอักษร | #F8FAFC / #0F172A | #0F172A / #F8FAFC | ตรวจ contrast กับ surface จริง |

ตัวอักษรเนื้อหา 16sp ขึ้นไป ปุ่มสัมผัสอย่างน้อย 48dp รองรับขยายตัวอักษรและ TalkBack; ไม่ใช้สีอย่างเดียว ไม่ใช้เอฟเฟกต์กะพริบ และไม่เปลี่ยนสีบทบาทตาม dynamic color ของเครื่อง

## 8. โครงสร้างที่เสนอ

เริ่มด้วย app module เดียวและแบ่ง package ตามหน้าที่ ลดภาระ build ในช่วงพิสูจน์การสื่อสาร แล้วค่อยแยก Gradle modules เมื่อขนาดทีม/โค้ดจำเป็น

```text
SOSAppPro/
├── docs/
│   ├── PROJECT_PLAN_TH.md
│   ├── protocol.md                 # schema, ACK, expiry, compatibility
│   └── device-test-matrix.md
├── app/
│   ├── src/main/AndroidManifest.xml
│   ├── src/main/java/<package>/
│   │   ├── SOSApplication.kt
│   │   ├── MainActivity.kt
│   │   ├── navigation/
│   │   ├── di/
│   │   ├── core/
│   │   │   ├── model/
│   │   │   ├── designsystem/        # theme, status badges, controls
│   │   │   ├── database/            # Room entities, DAOs, migrations
│   │   │   ├── transport/           # Transport interface, NearbyTransport
│   │   │   ├── relay/               # queue, dedup, priority, ACK, routing
│   │   │   ├── sync/                # WorkManager, API, receipts
│   │   │   ├── location/
│   │   │   ├── media/
│   │   │   └── security/
│   │   ├── data/repository/
│   │   ├── domain/usecase/
│   │   ├── service/                 # user-started connection session
│   │   └── feature/
│   │       ├── profile/
│   │       ├── nearby/
│   │       ├── sos/
│   │       ├── chat/
│   │       └── queue/
│   ├── src/main/res/values/         # Thai/default strings
│   ├── src/main/res/values-en/
│   ├── src/test/                    # relay/state/retry tests + FakeTransport
│   └── src/androidTest/             # Room, Compose, integration
├── backend/
│   ├── functions/                  # envelope ingestion, receipt signing
│   ├── firestore.rules
│   └── storage.rules
├── gradle/libs.versions.toml
├── build.gradle.kts
└── settings.gradle.kts
```

ต้นไม้เป็นแผน ยังไม่ได้สร้าง app/backend หรือกำหนด applicationId และยังไม่ pin dependency versions

## 9. สถาปัตยกรรมและข้อมูล

```text
Compose → ViewModel → UseCase/Repository → Room + app-private files
                                            ↕
                                      Persistent outbox
                                       ↙           ↘
                      RelayEngine / Nearby        CloudSync / WorkManager
                          ↕                              ↕
                    โทรศัพท์เครื่องอื่น             Ingest endpoint
                                                   ↕          ↕
                                               Firestore   Storage
```

ตารางหลัก: LocalProfile, PeerIdentity, Conversation, Message, Attachment, SosIncident, OutboxEntry, PeerReceipt, RecipientReceipt, CloudReceipt, SeenEnvelope และ PeerPresence

Envelope: protocolVersion, messageId, originId, destinationId/broadcast, incidentId, revision, kind, priority, createdAt, expiresAt, hopLimit, payloadHash, attachmentManifest, signature และ forwarding metadata แยกจากส่วนที่ต้นทางลงนาม

กติกาหลัก:

1. บันทึก message และ outbox แบบ transaction ก่อนแจ้งว่าเข้าคิวแล้ว; ผู้รับส่ง ACK หลังตรวจสอบและเก็บข้อมูลสำเร็จ
2. ใช้ messageId เป็น idempotency key ทั้ง peer และ Cloud; บันทึก dedup ถาวร ไม่ส่งวนกลับ peer เดิม; retry แบบ backoff+jitter และเชื่อมต่อใหม่แล้วทำต่อ
3. จำกัด hopLimit (เสนอเริ่ม 8) และอายุ envelope (เสนอ SOS update 24 ชั่วโมง, presence 5 นาที) เป็นค่าทดลอง ไม่ใช่ SLA; incident ที่ยังไม่ปิดยังอยู่ในประวัติพร้อมป้ายข้อมูลเก่า แม้ประกาศหมดอายุ
4. SOS ใช้ incident revision เพิ่มขึ้นจากเจ้าของ; cancel เป็น tombstone เก็บนานกว่าอายุ update สูงสุด เพื่อกัน update เก่าทำให้ SOS ฟื้นกลับ; ห้ามใช้เวลานาฬิกาเครื่องอย่างเดียวตัดสิน revision
5. เก็บ receivedAt แยกจากเวลาเจ้าของและแสดงความคลาดเคลื่อน/ความไม่แน่นอน; ทดสอบ clock skew และการ replay
6. สื่อเก็บใน app-private files ไม่เก็บ binary ใหญ่ใน Room; manifest มี hash, size, parts และสถานะต่อส่วน การได้รับ metadata อย่างเดียวไม่แสดง Sent ของไฟล์ทั้งชิ้น
7. จำกัดคิว จำนวน peer และ bandwidth ต่อ peer; เก็บ SOS/ACK ก่อนสื่อ ไม่ลบ incident ที่ยัง active อย่างเงียบ ๆ
8. receipt จากปลายทางและ Cloud ส่งกลับด้วย store-and-forward เช่นเดียวกับข้อมูล; ต้นทางอาจยังเห็น Pending/Sent จน receipt เดินทางกลับ

## 10. ความเป็นส่วนตัวและความเชื่อถือ

SOS ตั้งใจเผยแพร่ข้อความสั้นและพิกัดต่อผู้เข้าร่วมเครือข่าย ต้องบอกขอบเขตนี้ก่อนเปิด ไม่ใส่เบอร์โทรหรือข้อมูลสุขภาพลง discovery advertisement; advertisement ใช้เพียง service/session identifier และแลก envelope หลังเชื่อมต่อ

Nearby เข้ารหัสการเชื่อมต่อแต่ละคู่ แต่เครื่อง relay ยังเป็นขอบเขตความเชื่อถืออีกชั้น การแชตส่วนตัวต้องมี E2EE ระดับแอปและ signed identity bundle ที่ส่งต่อได้; self-signed identity พิสูจน์เพียงว่าเป็นกุญแจเดิม ไม่ใช่ชื่อจริง การเริ่มสนทนากับคนแปลกหน้าแสดง “ยังไม่ยืนยันตัวตน” และมี fingerprint/QR สำหรับยืนยันเมื่อทำได้ ห้ามอ้างว่า Nearby เพียงอย่างเดียวทำ E2EE ตลอด A–B–C

ขั้นทดลองใช้การยอมรับการเชื่อมต่อ/ตรวจรหัสระหว่างเครื่องทดสอบก่อน ส่วนโหมดเปิดรับคนแปลกหน้าในภัยพิบัติต้องมีการเลือกเข้าร่วมชัดเจน บังคับ schema/size limits, rate limits, replay protection และตรวจสอบ protocol ก่อนปล่อยภาคสนาม

Cloud เก็บและส่งต่อเฉพาะข้อมูลที่อยู่ในขอบเขตการซิงก์ตามนโยบายแอป พร้อมไฟล์แนบครบถ้วนตาม requirement; ไม่ดึงไฟล์ส่วนตัวอื่นในเครื่องขึ้น Cloud บัญชี Cloud ของแต่ละคนมี access rules แยก ไม่เปิด read/write สาธารณะ การถอน/ลบข้อมูลจากทุก peer ไม่สามารถรับประกันขณะออฟไลน์

## 11. แผนทดสอบและเกณฑ์ผ่าน

| การทดสอบ | วิธี | เกณฑ์ผ่าน |
|---|---|---|
| First launch offline | ติดตั้งแล้วเปิดครั้งแรกโดยไม่มี internet | สร้าง local profile, เก็บ SOS และข้อความได้โดยไม่รอ login |
| ไม่มี peer | FakeTransport + เครื่องจริงเดี่ยว | Pending คงอยู่; ปิด/เปิดแอปแล้วข้อความไม่หาย |
| Direct D2D | มือถือจริงอย่างน้อย 2 เครื่อง ต่างรุ่นถ้าเป็นไปได้ | ปิด mobile data/ตัด Wi-Fi จาก router แต่เปิดวิทยุ; text/SOS/รูป/วิดีโอถึง peer และ ACK ถูกต้อง |
| Multi-hop | มือถือจริงอย่างน้อย 3 เครื่อง A–B–C | A–C เชื่อมกันไม่ได้, B รับ/ส่งต่อ; C ได้ SOS และตอบแชตกลับ A ได้ มี logs ยืนยันแต่ละ hop |
| ไม่มีเส้นทางต่อเนื่อง | B รับจาก A แล้วออกจากระยะ ก่อนพบ C | ข้อมูลถูกเก็บแล้วส่งต่อภายหลัง ไม่ต้องออนไลน์ |
| Dedup/loop | ส่ง messageId เดิมซ้ำ/สร้างวง A–B–C–A | มี logical message เดียว ไม่เกิดการ relay ไม่รู้จบ |
| Interrupt media | ตัด link ระหว่างส่งไฟล์ แล้วเชื่อมใหม่ | ไฟล์ checksum ตรง retry ได้ และ SOS ยังได้ลำดับก่อน |
| Status correctness | จำลอง transfer success แต่ไม่มี app ACK; Cloud timeout | ไม่แสดง Sent/Synced ก่อน durable acknowledgement |
| Cloud before peer | มี internet แต่ไม่มีเครื่องใกล้เคียง | D2D Pending และ Cloud Synced แสดงคู่กันได้ |
| Gateway sync | B อัปโหลดแทน A แล้วนำ receipt กลับ | A เปลี่ยนสถานะเมื่อได้ receipt จริง ไม่มีรายการ Cloud ซ้ำ |
| Cloud partial failure | blob สำเร็จแต่ metadata ไม่ commit หรือกลับกัน | ยังไม่ Synced ทั้งรายการและ retry แบบ idempotent |
| SOS cancel/reorder | cancel มาก่อน update เก่า | incident ไม่เปิดซ้ำ แสดงเวลายกเลิก |
| Location unavailable | GPS ปิด/ในอาคาร/ไม่มี permission/พิกัดเก่า | SOS ยังส่งได้ พร้อมป้ายไม่มีพิกัดหรือเวลาตำแหน่งล่าสุด |
| Background | ล็อกหน้าจอ, Doze, low battery, reboot, force-stop | ระบุขอบเขตการ relay จริงและกู้คิวเมื่อกลับมา; ไม่อ้าง force-stop แล้วยังส่งได้ |
| Security/accessibility | tampered payload, fake role, TalkBack, font scaling | ปฏิเสธ payload ผิดรูป, แยก self-declared role, ใช้งานโดยไม่พึ่งสี |

2 เครื่องยืนยันได้เฉพาะ direct D2D ส่วนข้ออ้าง A → B → C ต้องมี 3 เครื่องจริง และต้องพิสูจน์ว่า A กับ C ไม่ติดต่อกันโดยตรง จะใช้ debug link allowlist เพื่อทดสอบตรรกะได้แต่ต้องมีการทดสอบระยะจริงเพิ่มด้วย

บันทึก OS/รุ่นมือถือ/Google Play services, permissions, ระยะและสิ่งกีดขวาง, discovery time, delivery/ACK latency, throughput, retry count และแบตเตอรี่ก่อน–หลัง ทำอย่างน้อย 20 รอบต่อกรณีหลักและรายงานจำนวนสำเร็จจริง ห้ามสรุปผลสนามจาก emulator หรือ simulator

## 12. ลำดับพัฒนาและจุดตัดสินใจ

1. **Connectivity spike:** Nearby 2 เครื่องจริง ส่งข้อความ/ไฟล์ วัดการหลุดและการ reconnect → ต้องผ่านก่อนลงแรง UI เต็ม
2. **Offline foundation:** Room, local profile, persistent outbox, สถานะและ FakeTransport tests
3. **Relay spike:** 3 เครื่อง, SOS และการตอบกลับ, dedup, expiry, cancel, signed envelopes → ตัดสินความเป็นไปได้หลายทอดจากผลจริง
4. **Core application:** หน้าจอทั้ง 5, โหมดกู้ภัย, media queue และการขอสิทธิ์
5. **Cloud:** ผูกบัญชี, upload gateway, receipts, access rules และ failure recovery
6. **Field pilot:** ทดสอบ OEM/Android หลายรุ่น, background, แบตเตอรี่, การอ่านสถานะในสถานการณ์จริง แล้วกำหนดข้อจำกัดรุ่นเปิดตัว

เอกสารนี้เป็นแผนเริ่มต้น ครอบคลุม text/images/videos แต่ไม่รวม voice/video call, nationwide mesh, แผนที่ออนไลน์ที่ใช้แทนออฟไลน์ หรือการรับประกันว่าเจ้าหน้าที่เห็นทุก SOS
