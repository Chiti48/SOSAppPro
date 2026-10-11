# ผลตรวจข้อกำหนด Off-Grid SOS & Nearby Share

วันที่ตรวจ: 9 ตุลาคม 2026 (Asia/Bangkok)  
โครงการ: SOSAppPro รุ่น 0.6.0 / versionCode 7  
ฐาน Git: `263e179` รวมไฟล์ที่แก้ไขและเพิ่มอยู่ใน working tree ณ เวลาตรวจ

## ข้อสรุป

**ยังไม่ครบตามโจทย์ทั้งหมด** มีระบบ SOS ออฟไลน์ ฐานข้อมูลและคิวถาวร แชตข้อความ Nearby แบบเชื่อมตรง ระบบบัญชี และการอัปโหลดโปรไฟล์/SOS ขึ้น Cloud แล้ว แต่ยังขาดรูป/วิดีโอออฟไลน์ สถานะกู้ภัยสีน้ำเงินที่ประกาศถึงเครื่องอื่น แชตหลายทอด และการซิงก์ประวัติแชต Nearby ขึ้น Cloud นอกจากนี้ขั้นตอนเปิด SOS ยังไม่ทำให้ทุกเครื่องในระยะเห็นสถานะทันทีโดยอัตโนมัติ

การตรวจรอบนี้อ่าน implementation, UI, protocol, local DB, worker และชุดทดสอบจริง ไม่ใช้ README เป็นข้อสรุปเพียงอย่างเดียว ไม่ได้แก้ source code ของแอป

คำว่า “มีแล้ว” หมายถึงมี implementation รองรับ โดยระบุหลักฐานและข้อจำกัดการทดสอบแยกกัน ไม่เท่ากับรับรองว่าครบทุกสถานการณ์ใช้งานจริง

## ตารางเทียบโจทย์

| ข้อในโจทย์ | ผลตรวจ | สิ่งที่พบและเงื่อนไข |
|---|---|---|
| 1.1 สื่อสารเมื่อไม่มี cellular, hotspot หรือ infrastructure | มีแล้วสำหรับ SOS/ข้อความแบบเชื่อมตรง; หลักฐานยังไม่ครบทุกกรณี | ใช้ Nearby Connections `P2P_CLUSTER` ไม่ต้องส่งข้อมูลผ่าน Firebase ในเส้นทางนี้ ต้องเปิดวิทยุ/สิทธิ์และเครือข่ายในแอป มีรายงานผู้ใช้ว่าทดสอบระหว่างเครื่องผ่าน |
| 1.2 สมาร์ทโฟนติดตั้งแอปเดียวกัน ติดต่อ D2D ผ่าน Wi-Fi/Bluetooth | มีแล้ว | ใช้ service ID เดียวกัน มี discovery, request/accept connection และส่ง payload ข้าม endpoint รุ่นที่คุยกันต้องรองรับ protocol เดียวกัน |
| 1.3.1 แชตข้อความ | มีแล้วบางส่วน | Nearby เป็นแชต 1:1 เชื่อมตรง มีคิวและ ACK; Cloud เป็นอีกระบบหนึ่ง ไม่มีแชตหลายทอด |
| 1.3.1 แชตรูปภาพ | ยังไม่ครบ | รองรับ JPG/PNG/WebP ผ่าน Cloud Storage สูงสุด 10 MB แต่ไม่มีไฟล์ภาพผ่าน Nearby |
| 1.3.1 แชตวิดีโอ | ยังไม่มี | MIME ที่อนุญาตไม่มี `video/*`; DirectPacket/DirectMessage รองรับข้อความเท่านั้น |
| 1.3.2 สมาชิกและเก็บข้อมูลบน Cloud เมื่อมีอินเทอร์เน็ต | มีแล้วในขอบเขตที่ทำ | Google Sign-In, ผูก UID, แยกบัญชีในเครื่อง และอัปโหลดโปรไฟล์/SOS ของตนเอง; มี Cloud chat แยกต่างหาก หลักฐานทดสอบ Cloud end-to-end เดิมใช้ Emulator |
| 1.3.3 สมาร์ทโฟน | รองรับ Android | `minSdk 26` และมีหลักฐานติดตั้งบน vivo V2050 Android 13 ไม่พบ iOS แต่โจทย์ไม่ได้กำหนดว่าต้องรองรับทั้งสองระบบ จึงไม่ถือว่าขาด iOS เป็นข้อไม่ผ่าน |
| 1.3.4.1 เปิด/ปิด SOS และแสดงสีแดงบนเครื่องอื่นทันที | มีบางส่วน | มีสร้าง/ยกเลิก SOS และการ์ดสีแดงเมื่อรับข้อมูลแล้ว แต่เปิด SOS ไม่ได้เปิด Nearby ให้อัตโนมัติ ต้องยืนยัน connection และรอรอบส่ง |
| 1.3.4.2 แตะสถานะผู้ขอความช่วยเหลือเพื่อเข้าสู่แชต | มีแล้ว | การ์ด SOS เรียกเปิดห้องตาม `originNodeId`; หาก SOS มาหลายทอด ห้องเปิดได้แต่ข้อความจะค้างจนเชื่อมตรงกับต้นทาง |
| 1.3.4.3 เปิด/ปิดโหมดหน่วยกู้ภัยและประกาศสีน้ำเงิน | ยังไม่ครบ | มี switch `rescuer` และปุ่มบันทึกโปรไฟล์ แต่ไม่มี packet ประกาศสถานะ ไม่มี remote rescuer directory/การ์ดสีน้ำเงินตามบทบาท |
| 1.4.1.1 SOS ข้อความสั้น + พิกัดล่าสุดผ่าน Nearby เมื่อออฟไลน์ | มีบางส่วน | ข้อความไม่เกิน 240 ตัวอักษร แนบ lat/lon/accuracy/capturedAt ได้ แต่ต้องกดอ่านพิกัดเอง; เปิด SOS ได้โดยไม่มีพิกัดและไม่เริ่มวิทยุเอง |
| 1.4.1.2 คิวในเครื่องและซิงก์เมื่อออนไลน์ | มีบางส่วน | SOS/โปรไฟล์ตนเองมี transactional outbox + WorkManager; Cloud chat มีคิวของตนเอง แต่ Nearby chat ไม่ซิงก์ Cloud และ SOS ที่รับต่อมาไม่อัปโหลดแทนต้นทาง |
| 1.4.1.3 UI ค้างส่ง/ส่งแล้ว/ซิงก์แล้ว | ครบสำหรับ SOS ของตนเอง | Pending, Sent และ Synced อิง revision/ACK จริง; แชต Nearby มีรอส่ง/ผู้รับบันทึกแล้ว ไม่มี Synced |
| 1.4.1.3 ตัวอย่างทดสอบอย่างน้อย 2 เครื่อง | มีผลรายงานจากผู้ใช้; ยังขาดบันทึกตรวจรับครบโจทย์ | เอกสารล่าสุดระบุเชื่อมต่อและแชตออฟไลน์ระหว่างเครื่องผ่าน ยังไม่พบหลักฐานครบชุด red/blue/media/sync หรือ radio multi-hop |
| 1.4.2.1 ทุกฟีเจอร์หลักทำงานออฟไลน์ อ่าน local DB | ยังไม่ครบทั้งโจทย์ | โปรไฟล์, SOS, Nearby text, ประวัติที่มีใน Room ใช้ออฟไลน์ได้ แต่ภาพ/วิดีโอออฟไลน์ยังขาด; Cloud room/ไฟล์ที่ยังไม่ดาวน์โหลดต้องพึ่งอินเทอร์เน็ต |
| 1.5 เครือข่ายหลายทอด ทุกอุปกรณ์สื่อสารถึงกันผ่าน nodes | ยังไม่ครบ | มี application relay สำหรับ SOS จำกัด 8 hops และอายุ 24 ชั่วโมง แต่แชตไม่ relay และยังไม่มีหลักฐานวิทยุ 3 เครื่อง A–B–C ที่แยก A–C |

การใช้ Nearby แทนการเขียน Bluetooth LE หรือ Wi-Fi Direct เองสอดคล้องกับตัวเลือกในโจทย์ ไม่จำเป็นต้องทำทุก protocol พร้อมกัน อย่างไรก็ตามการใช้ `P2P_CLUSTER` ไม่ใช่หลักฐานว่าแชตในแอปถูกส่งหลายทอดแล้ว ต้องดูเส้นทาง forwarding ของข้อมูลแต่ละประเภท

## ช่องว่างหลักและหลักฐานจากโค้ด

### 1. รูปภาพและวิดีโอยังไม่ครบในบริบท Off-Grid

- [ChatService.kt:25](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/ChatService.kt:25) อนุญาต JPEG, PNG, WebP, PDF, TXT เท่านั้น ไม่มีวิดีโอ
- [ChatService.kt:190](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/ChatService.kt:190) อัปโหลดไฟล์ผ่าน Firebase Storage แล้วเขียนข้อความลง Firestore
- [DirectDatabase.kt:12](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/DirectDatabase.kt:12) เก็บข้อความ Nearby เป็น text/payload ไม่มี metadata หรือคิวรับส่งไฟล์
- [NearbyRelay.kt:42](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/relay/NearbyRelay.kt:42) รับ byte payload ไม่เกิน 32,000 bytes และไม่มีเส้นทางรับ file/stream payload

ตรวจพบว่าค่า `storageBucket` ใน config ของเครื่องนี้มีค่าแล้ว จึงไม่สรุปว่า Cloud Storage ยังไม่ได้ตั้งค่า แต่รอบนี้ไม่ได้ตรวจการอัปโหลดไฟล์ไป bucket จริง และการมี bucket ไม่เพิ่มความสามารถส่งภาพออฟไลน์

### 2. โหมดกู้ภัยยังเป็นข้อมูลโปรไฟล์ของเจ้าของเครื่อง

[SosAppScreen.kt:299](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/ui/SosAppScreen.kt:299) เปลี่ยนค่าฟอร์ม `rescuer` และต้องกดบันทึก; [SosRepository.kt:24](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/data/SosRepository.kt:24) เก็บลง Room/outbox ส่วน [CloudBackend.kt:98](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/cloud/CloudBackend.kt:98) อัปโหลดฟิลด์นี้ไป Cloud

ไม่มี rescuer/presence ใน [SosBody](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/domain/Protocol.kt:18) และไม่มีการกระจายโปรไฟล์ผ่าน Nearby จึงยังไม่มีทางให้เครื่องอื่นรู้ว่าเปิด/ปิดโหมดกู้ภัย สีน้ำเงินของ badge “Sent” เป็นสถานะส่งข้อมูล ไม่ใช่สถานะหน่วยกู้ภัยตามโจทย์

### 3. แชตหลายทอดยังไม่รองรับ แม้รับ SOS หลายทอดได้

[NearbyRelay.kt:150](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/relay/NearbyRelay.kt:150) ส่ง SOS ที่เก็บไว้ต่อไปยัง peers และลด hops ขณะที่ [DirectChatLink.kt:64](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/DirectChatLink.kt:64) ส่งแชตเฉพาะเมื่อ endpoint ที่เชื่อมอยู่ยืนยันตัวตนตรงกับผู้รับ

ตัวอย่าง: A ส่ง SOS → B ส่งต่อ → C เห็น SOS ของ A และแตะเปิดห้องได้ แต่ C ส่งข้อความกลับ A ผ่าน B ไม่ได้ ข้อความค้างใน Room จน C เชื่อมตรงกับ A จึงยังไม่ตรงเงื่อนไขที่ทุก node ติดต่อสนทนากันผ่านเครื่องตัวกลาง

นอกจากนี้ UI เริ่มห้อง Nearby ใหม่จาก SOS ที่ได้รับหรือข้อความขาเข้า ไม่มีปุ่มเริ่มแชตกับ peer ปกติที่ไม่เคยส่ง SOS/ไม่เคยมีห้องมาก่อน ดู [DirectChatScreen.kt:39](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/DirectChatScreen.kt:39)

### 4. แชต Nearby และ Cloud เป็นคนละชุดข้อมูล

Nearby ใช้ `direct_rooms/direct_messages`; Cloud ใช้ `chat_rooms/chat_messages` ไม่มี worker ย้ายหรือซิงก์ direct messages ไป Cloud และไม่มีสถานะ cloud acknowledgement ใน DirectMessage

[CloudSyncWorker.kt:36](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/cloud/CloudSyncWorker.kt:36) ทำงานเมื่อมี config/บัญชี และอ่านเฉพาะ outbox ของ SOS/โปรไฟล์ ส่วน [CloudBackend.kt:102](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/cloud/CloudBackend.kt:102) อนุญาตเฉพาะ SOS ที่เป็นเจ้าของ

ถ้าตีความ “คิวข้อความและซิงก์ Cloud” รวมข้อความสนทนาออฟไลน์ ยังไม่ผ่าน ส่วนการให้อุปกรณ์อื่นเป็น gateway อัปโหลด SOS แทนผู้ประสบภัยเป็นขอบเขตที่ควรยืนยันเพิ่มเติม ไม่เหมารวมว่าเป็นข้อบังคับที่โจทย์ระบุชัด

### 5. เปิด SOS ยังไม่ประกาศทันที และพิกัดไม่ถูกแนบอัตโนมัติ

[MainActivity.kt:173](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/MainActivity.kt:173) แยก action เปิด Nearby, อ่านพิกัด และบันทึก SOS ออกจากกัน การบันทึก SOS ไม่เรียกเปิด relay หรืออ่าน GPS

[NearbyRelay.kt:133](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/relay/NearbyRelay.kt:133) ต้อง accept connection ผ่าน UI และ loop ที่บรรทัด 125 ตรวจส่ง SOS ทุกประมาณ 5 รอบ รอบละอย่างน้อย 1 วินาทีรวมเวลาทำงาน จึงไม่ใช่การ push ทันทีทุกครั้งที่เปลี่ยนสถานะ และยังไม่มีผลวัด latency บนอุปกรณ์จริง

พิกัดล่าสุดจากระบบใช้ได้เมื่อกดอ่านและอายุไม่เกิน 5 นาที มิฉะนั้นรอ GPS สูงสุด 15 วินาที แต่ `fix` ที่เคยอ่านไว้ใน Activity ไม่ถูกตรวจอายุซ้ำตอนกดบันทึก และ SOS เดิม fallback ใช้พิกัดเดิมได้ จึงไม่รับประกันว่าเป็นพิกัดล่าสุดขณะส่ง ดู [MainActivity.kt:131](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/MainActivity.kt:131) และ [SosRepository.kt:46](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/data/SosRepository.kt:46)

การยอมให้ส่งโดยไม่มี GPS ช่วยไม่ให้ SOS ถูกขัดขวาง แต่ UI/เกณฑ์ตรวจรับควรระบุ “ไม่มีพิกัด” และ “พิกัดเก่า” ให้ชัด ไม่กล่าวว่าทุก SOS มีพิกัดล่าสุดแล้ว

## ประเด็นเพิ่มเติมที่พบจากการอ่านโค้ด

ประเด็นต่อไปนี้เป็นข้อสังเกตเชิงตรรกะจาก source code รอบนี้ ยังไม่ได้เพิ่มหรือรันทดสอบ Android เพื่อจำลองกรณีดังกล่าว

1. **SOS ยังเปิดอยู่แต่หยุดส่งต่อหลัง 24 ชั่วโมง:** `saveSos()` ตั้ง `expiresAt = time + DAY_MS`; `relayCandidates()` เลือกเฉพาะรายการไม่หมดอายุ แต่ `activeSos()` และ UI ยังถือว่า active จนกดปิด แอปมีข้อความบอกหมดเวลาส่งต่อ แต่ไม่มีการต่ออายุอัตโนมัติ กรณีภัยพิบัติข้ามวันจึงต้องบันทึกอัปเดตใหม่ ดู [Database.kt:63](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/data/Database.kt:63), [Database.kt:78](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/data/Database.kt:78)
2. **รับสำเนาที่เหลือ hops มากขึ้นไม่เพิ่มระยะส่งต่อของข้อมูลเดิม:** [SosRepository.kt:85](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/data/SosRepository.kt:85) คืนผลทันทีเมื่อ revision เดิมและ payload ตรงกัน ตัวอย่างรับครั้งแรกด้วย hops=0 แล้วพบต้นทางโดยตรงและรับ payload เดิมด้วย hops=7 ค่าในฐานยังเป็น 0 จึงไม่ถูกเลือกส่งต่อ ต้องเพิ่มกรณีทดสอบเส้นทางเปลี่ยน/หลายเส้นทางก่อนอ้างความครอบคลุม mesh
3. **ไฟล์ Cloud ที่เคยเปิดไม่ได้ถูกเก็บถาวรทั้งหมด:** ดาวน์โหลดไว้ใน `context.cacheDir` ที่ [ChatService.kt:183](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/ChatService.kt:183) เมื่อ cache ถูกล้างต้องโหลดใหม่ จึงไม่รับประกันการเปิดไฟล์เดิมออฟไลน์ตลอดเวลา
4. **บริการวิทยุไม่กลับมาทำงานเองทุกกรณี:** RelayService คืน `START_NOT_STICKY`; หลังบริการถูกหยุด/force-stop ต้องเปิดใช้งานอีกครั้ง ประวัติและคิวยังคงอยู่ แต่ไม่ควรตีความว่ามีคิวแล้วหมายถึงกำลังส่งอยู่ตลอด ดู [RelayService.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/relay/RelayService.kt:20)

แผนที่ออฟไลน์, Phone Auth, push notification, กู้ประวัติ Cloud ข้ามเครื่อง และการยืนยันใบอนุญาตเจ้าหน้าที่ไม่ได้ระบุเป็นข้อบังคับในโจทย์นี้ จึงไม่ใช้เป็นเหตุเพิ่มรายการ “ไม่ผ่าน”

## หลักฐานทดสอบ

### รันใหม่ในการตรวจวันที่ 9 ตุลาคม 2026

| คำสั่ง/รายการ | ผล |
|---|---|
| `.\gradlew.ps1 :app:testEmulatorDebugUnitTest :app:lintEmulatorDebug --console=plain` | BUILD SUCCESSFUL; ProtocolTest 5 ผ่าน, 0 failed/errors/skipped |
| Android lint ของ emulatorDebug | 0 errors, 29 warnings |
| `node --test tests/firebase-config.test.mjs` | 7 ผ่าน, 0 failed |
| `npm run test:emulators` | 9 ผ่าน, 0 failed; ทดสอบ rules บน Auth/Firestore/Storage emulators ของ `demo-sosapppro` |
| `adb devices -l` | ไม่มีอุปกรณ์เชื่อมต่อ จึงไม่ได้รัน instrumentation/UI/radio ซ้ำ |

รวม automated tests ที่รันใหม่ 21 ข้อ ไม่รวม instrumentation จากรอบก่อน ข้อความ PERMISSION_DENIED ใน log ของ rules tests มาจากกรณีทดสอบที่คาดให้ปฏิเสธ การสรุปผ่านอิงผล test runner และ exit code 0

หลักฐานรอบนี้: [unit-results.xml](C:/Users/gtsgr/SOSAppPro/output/verification/requirements-audit-20261009/unit-results.xml), [lint-results.xml](C:/Users/gtsgr/SOSAppPro/output/verification/requirements-audit-20261009/lint-results.xml), [rules-tests.log](C:/Users/gtsgr/SOSAppPro/output/verification/requirements-audit-20261009/rules-tests.log) การทดสอบ config แสดงผลในบทสนทนานี้ ไม่ได้บันทึก log แยก

### หลักฐานเดิมและผลรายงานจากผู้ใช้

- [settings 0.6.0](C:/Users/gtsgr/SOSAppPro/output/verification/settings-060/RESULTS.md) บันทึก instrumentation 5 ข้อผ่าน และ layout rerun 2 ข้อ รวมถึงติดตั้ง/เปิดแอปบน vivo V2050
- [auth 0.5.0](C:/Users/gtsgr/SOSAppPro/output/verification/auth-050/RESULTS.md) บันทึก instrumentation 13 ข้อผ่าน มีแยกบัญชี, Room persistence, Google-session handling ที่ทดสอบด้วย Auth Emulator และ regression ของแชต
- [direct chat 0.4.0](C:/Users/gtsgr/SOSAppPro/output/verification/direct-chat-040/RESULTS.md) ระบุชัดว่า protocol delivery ใช้ in-process transport และ Room จริง ไม่ใช่วิทยุระหว่างโทรศัพท์สองเครื่อง
- [SETTINGS_TH.md:33](C:/Users/gtsgr/SOSAppPro/docs/SETTINGS_TH.md:33) และ [AUTH_ACCOUNTS_TH.md:34](C:/Users/gtsgr/SOSAppPro/docs/AUTH_ACCOUNTS_TH.md:34) บันทึกว่า **วันที่ 8 ตุลาคม ผู้ใช้ยืนยันเชื่อมต่อและส่งแชตออฟไลน์ระหว่างเครื่อง รวมถึงเปลี่ยนบัญชี Google จริงสำเร็จ** ต้องนับหลักฐานนี้ ไม่ควรกล่าวว่าไม่เคยทดสอบสองเครื่องเลย
- อย่างไรก็ตามยังไม่มีบันทึกตรวจรับครบทุกฟีเจอร์/รายละเอียดอุปกรณ์ทั้งคู่ สภาพเครือข่าย ผลเวลารับ SOS และหลักฐาน 3-node radio ส่วนผล Google sign-in ไม่ได้ยืนยันการซิงก์ทุกชนิดข้อมูลไป production โดยตัวมันเอง
- ข้อความเก่าบางส่วนใน README/TESTING ที่บอกว่ายังไม่เคยทดสอบจริงควรปรับให้สอดคล้องกับรายงานล่าสุดและระบุประเภทหลักฐาน

การผ่าน unit/rules/lint ยืนยันความถูกต้องในขอบเขตชุดตรวจเหล่านั้น ไม่พิสูจน์ฟีเจอร์ที่ยังไม่มี implementation หรือพฤติกรรมวิทยุจริง

## งานที่ต้องทำเพื่อปิดช่องว่างของโจทย์

1. เพิ่มการประกาศเปิด/ปิดบทบาทกู้ภัยผ่าน Nearby พร้อมจัดเก็บ remote presence และแสดงสีน้ำเงิน รวมทั้งกำหนดการหมดอายุของสถานะเมื่ออุปกรณ์หายไป
2. เชื่อมขั้นตอนเปิด SOS กับความพร้อมของ Nearby และการอ่าน/ใช้พิกัดล่าสุด กำหนดเกณฑ์เวลาเผยแพร่และเหตุที่ยังส่งไม่ได้ให้เห็นชัด พร้อมทดสอบการเปิดและยกเลิกจากอีกเครื่อง
3. เพิ่มภาพและวิดีโอในแชตออฟไลน์ รวม local file storage, transfer queue, retry/resume, deduplication และ ACK หลังผู้รับบันทึกไฟล์ครบ
4. เพิ่ม routing/relay สำหรับข้อความสนทนาระหว่างต้นทางกับปลายทางผ่าน node กลาง รวม receipt ที่เดินทางกลับได้ โดยกำหนดความเป็นส่วนตัวของข้อมูลที่ผ่านเครื่องอื่น
5. เพิ่มเส้นทางซิงก์ประวัติ Nearby ไป Cloud ภายใต้บัญชี/สิทธิ์ที่ถูกต้อง ให้ message ID เดิมไม่สร้างข้อมูลซ้ำ และแสดงสถานะซิงก์ตามหลักฐานจาก server
6. บันทึก acceptance test ด้วยโทรศัพท์จริงอย่างน้อย 2 เครื่อง และ 3 เครื่องสำหรับ multi-hop พร้อมอัปเดตเอกสารสถานะเดียวกันทั้งโครงการ

## ชุดตรวจรับที่ควรใช้หลังแก้ครบ

| สถานการณ์ | เกณฑ์ตรวจรับ |
|---|---|
| สองเครื่อง ไม่มีอินเทอร์เน็ต | ปิด mobile data และไม่เชื่อม router/hotspot; เปิด Wi-Fi/Bluetooth radio ตามที่แอปต้องใช้ บันทึกรุ่น/OS/เวอร์ชันแอปทั้งคู่ |
| เปิด SOS และยกเลิก | B เห็นข้อความ พิกัด/อายุพิกัด และสีแดงของ A; เมื่อปิด SOS สถานะเปลี่ยนทั้งคู่ วัดเวลาแต่ละขั้นตอนและการยืนยัน connection |
| โหมดกู้ภัย | เปิด/ปิดที่ B แล้ว A เห็น/เลิกแสดงสถานะสีน้ำเงินตามค่าปัจจุบัน ตรวจไม่สับสนกับ badge ส่งข้อความ |
| แตะสถานะเปิดแชต | จาก SOS ที่รับมา เปิดห้องกับต้นทางที่ถูกต้อง ทดสอบชื่อซ้ำไม่ส่งผิดอุปกรณ์ |
| ข้อความ/รูป/วิดีโอ | ส่งและเปิดได้ทั้งสองฝั่งโดยไม่มีอินเทอร์เน็ต ตรวจจำนวน/เนื้อหา/ขนาดหรือ hash ของไฟล์ให้ตรง |
| หลุดระยะและเปิดแอปใหม่ | ข้อความและไฟล์ค้างส่งไม่หาย กลับมาเชื่อมแล้วรับครั้งเดียว สถานะส่งแล้วเกิดหลังผู้รับบันทึกจริง |
| กลับมาออนไลน์ | คิวที่กำหนดให้ซิงก์ขึ้น Cloud ได้ข้อมูลตรงกัน ไม่ซ้ำ และ UI เปลี่ยนเป็นซิงก์แล้วหลัง server ยืนยัน |
| สามเครื่อง A–B–C | พิสูจน์ว่า A ไม่ได้เชื่อมตรงกับ C; SOS และแชต A↔C ผ่าน B ได้ รวม receipt ย้อนกลับและการยกเลิก |
| Store-and-forward | B รับจาก A แล้วแยกจาก A ก่อนพบ C; ส่งต่อได้ตามอายุ/hops ที่กำหนด |
| สถานะนานเกินหนึ่งวัน/เปลี่ยนเส้นทาง | ทดสอบ SOS ยัง active, TTL หมด, duplicate ที่ hops มากขึ้น และการปิดคำขอที่ peer กลับมาเชื่อมภายหลัง |

**ข้อวินิจฉัยสำหรับส่งงาน: มีแกนหลักของต้นแบบแล้ว แต่ยังไม่ควรระบุว่าตรงโจทย์ Off-Grid SOS & Nearby Share ครบถ้วนจนกว่าจะปิดช่องว่างด้าน media, rescuer presence, multi-hop chat, Nearby-to-Cloud sync และหลักฐานตรวจรับตามตารางข้างต้น**
