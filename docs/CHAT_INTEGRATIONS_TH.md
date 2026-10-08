# Chat, การแจ้งเตือน และไฟล์แนบ — รุ่น 0.3.1

รุ่น 0.3.1 ปรับรายการห้องพร้อมจำนวนข้อความใหม่ บับเบิลแยกฝั่ง วัน/เวลา สถานะส่ง รูปตัวอย่างในบทสนทนา และช่องพิมพ์พร้อมปุ่มแนบไฟล์ รูปตัวอย่างย่อขนาดระหว่าง decode เพื่อจำกัดหน่วยความจำ และเปิดไฟล์เต็มผ่านแอปที่รองรับได้

## วิธีใช้

1. ผูกบัญชี Google ที่หน้าโปรไฟล์ทั้งสองฝ่าย แล้วเปิดแท็บ **แชต**
2. กด **สร้างห้อง** ตั้งชื่อ → **คัดลอกรหัสเชิญ** → ส่งรหัสให้คู่สนทนาด้วยช่องทางที่ต้องการ
3. อีกฝ่ายกด **เข้าร่วมด้วยรหัส** ห้องรับได้ 2 บัญชี รหัสเชิญใช้เพิ่มสมาชิกคนที่สองได้ครั้งเดียว ควรส่งให้คนที่ต้องการเชิญเท่านั้น
4. ส่งข้อความหรือแนบ JPG, PNG, WebP, PDF, TXT ขนาดไม่เกิน 10 MB ต่อข้อความ
5. เปิดไฟล์ผ่านปุ่มในข้อความ แอปดาวน์โหลดด้วยสิทธิ์สมาชิกห้องแล้วส่งต่อให้แอปที่รองรับไฟล์นั้น ไม่มีการสร้างลิงก์ดาวน์โหลดสาธารณะ
6. ช่องค้นหารองรับชื่อห้อง ข้อความ และชื่อไฟล์ที่โหลดลงเครื่องแล้ว; กรองห้องที่ยังไม่อ่าน และในห้องกรองรูปภาพ/ไฟล์/รายการรอส่งได้

## สถานะและขอบเขต

- **รอส่ง:** บันทึกใน Room แล้ว WorkManager จะส่งเมื่อมีอินเทอร์เน็ต
- **Cloud เก็บแล้ว:** ยืนยันจากเซิร์ฟเวอร์ ไม่ใช่การยืนยันว่าคู่สนทนาอ่านแล้ว
- **ส่งไม่สำเร็จ:** เก็บข้อมูลในเครื่องและมีปุ่มลองใหม่
- **ข้อความใหม่:** จำนวนรายการที่ยังไม่เปิดอ่านบนอุปกรณ์นี้ แสดงที่ห้องและ badge แท็บแชต เมื่อเปิดห้องจะเคลียร์เฉพาะห้องนั้น
- การแจ้งเตือนรอบนี้เป็น **in-app** รับข้อมูลเมื่อแอปเปิดอยู่/กลับมาเปิด ไม่มี push ขณะปิดแอป และไม่มี read receipt ส่งให้อีกฝ่าย
- แชตรุ่นนี้ผ่าน Cloud; ข้อความค้างบันทึกออฟไลน์ได้ แต่ส่งหาอีกฝ่ายต้องใช้อินเทอร์เน็ต Nearby ของ SOS เดิมคงอยู่ ยังไม่มี Nearby/multi-hop สำหรับข้อความแชต
- รับ 100 ข้อความล่าสุดต่อห้อง และมี **โหลดข้อความก่อนหน้า** สำหรับประวัติที่เก่ากว่า การค้นหาเป็นการค้นข้อมูลที่โหลดแล้ว ไม่ใช่ full-text search บน server
- ใช้ Auth + member rules จำกัดการเข้าถึง และ TLS ของ Firebase; ยังไม่ใช่การเข้ารหัสแชตแบบ E2EE

## ข้อมูลและการอัปเกรด

- Room schema 1→2: เพิ่ม `chat_rooms`, `chat_messages` โดยเก็บ users/messages/outbox/peer_receipts เดิมทั้งหมด
- ตารางข้อความแชตเก็บทั้งข้อมูลและ state ของคิวส่งในแถวเดียว จึงไม่มีกรณีบันทึกข้อความสำเร็จแต่ไม่ได้สร้างคิว
- Local primary key แยก accountUid + messageId; server message UUID เดิมใช้ในการลองส่งซ้ำ ป้องกันเอกสารซ้ำ
- Firestore: `conversations/{roomId}` และ `conversations/{roomId}/messages/{messageId}`
- Storage: `chat/{roomId}/{senderUid}/{messageId}`; อัปโหลดครั้งเดียว ไม่อนุญาตเขียนทับไฟล์ที่ส่งแล้ว
- สมาชิกห้องและข้อความแก้ไขไม่ได้หลังเข้าห้องครบสองบัญชี รุ่นนี้ยังไม่มีออกจากห้อง/ลบห้อง/แก้ข้อความ

## ตั้งค่า Storage จริง

ตั้งค่าแล้ววันที่ 8 ตุลาคม 2026: `sosapp-8a3ef.firebasestorage.app` อยู่ `US-WEST1` ตาม bucket ที่สร้างใน Console ส่วน Firestore `(default)` อยู่ `asia-southeast1` รุ่น Cloud อ่านชื่อ bucket จาก `cloud.properties` ซึ่งไม่เก็บใน Git

Deploy Firestore และ Storage rules แล้ว พร้อมสิทธิ์ `roles/firebaserules.firestoreServiceAgent` ให้ Storage service agent เพื่ออ่านสมาชิกห้องจาก Firestore การทดสอบไฟล์สังเคราะห์บน bucket จริง (upload/download/compare/delete) ผ่านด้วยบัญชี CLI/IAM; การทดสอบนี้แยกจากการตรวจสิทธิ์สมาชิกด้วย Emulator และไม่ใช่หลักฐานการส่งระหว่างบัญชี Google จริงสองบัญชี

Firebase Storage ต้องใช้แผน Blaze และ bucket ที่ provision แล้วตาม [ข้อกำหนด Firebase](https://firebase.google.com/docs/storage/faqs-storage-changes-announced-sept-2024)

หลังเปิด Storage ให้ตั้ง `storageBucket=ชื่อ-bucket` ใน `cloud.properties` (ไม่ใส่ `gs://`) หรือดึง SDK config ใหม่แล้วใช้ `scripts/import-firebase-config.mjs` จากนั้น:

```powershell
npx firebase deploy --config firebase.cloud.json --project sosapp-8a3ef --only firestore,storage
.\gradlew.ps1 :app:assembleCloudDebug
```

ถ้ายังไม่มี bucket ปุ่มแนบไฟล์จะปิดพร้อมคำอธิบาย แต่ข้อความแชตยังใช้งานได้ การเปิดบริการ Storage ไม่ใช่การเปิด public access

## ทดสอบ

```powershell
.\scripts\start-emulators.ps1
# อีก terminal
$env:FIRESTORE_EMULATOR_HOST='127.0.0.1:8080'
$env:FIREBASE_STORAGE_EMULATOR_HOST='127.0.0.1:9199'
npm run test:rules
```

ทดสอบบนโทรศัพท์ให้ใช้ `emulatorHost=127.0.0.1` และ `adb -s SERIAL reverse tcp:9099 tcp:9099` เช่นเดียวกับพอร์ต 8080 และ 9199; build/install เฉพาะ package `.emulator` สำหรับ instrumentation

- `ChatMigrationTest`: ตรวจข้อมูลบัญชี/UUID/SOS/outbox/peer receipts เดิมหลัง migration
- `ChatIntegrationTest`: สองบัญชีจำลอง ส่งข้อความตอบกลับ ส่ง/ดาวน์โหลดไฟล์ส่วนตัว unread และกันข้อมูลซ้ำ รวมถึงคิวที่คงอยู่หลังเปิดฐานข้อมูลใหม่
- `ChatLayoutTest`: กรองห้องยังไม่อ่าน ค้นหาข้อความ ปุ่มส่ง รูปตัวอย่างจากไฟล์ในเครื่อง และภาพหน้าจอ
- `tests/chat.rules.test.mjs`: invitation/member authorization, forged sender/schema, immutable messages/files, จำกัด MIME/size และปฏิเสธคนนอก

ผล Emulator ไม่ใช่หลักฐานทดสอบ Firebase Storage จริง และไม่พิสูจน์การส่งแชตผ่าน Nearby
