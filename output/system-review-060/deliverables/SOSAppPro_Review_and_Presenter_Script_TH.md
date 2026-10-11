# SOSAppPro — รีวิวระบบและสคริปต์นำเสนอภาษาไทย

จัดทำเสร็จ: 9 ตุลาคม 2026 • สถานะโค้ดและหลักฐานอ้างอิง: 8 ตุลาคม 2026 • แอป 0.6.0 (versionCode 7) • Room schema 3

เอกสารนี้ประกอบด้วยรีวิวปัจจุบัน สคริปต์พูดตามสไลด์ 18 หน้า ลำดับสาธิต และรายละเอียดฐานข้อมูล ใช้คู่กับ SOSAppPro_System_Schema_0.6.0.pptx ซึ่งมีบทพูดใน Speaker Notes ด้วย เวลานำเสนอโดยประมาณ 15–18 นาที ไม่รวมสาธิตจริง ทั้งนี้ปรับตามจังหวะพูดได้

## 1. ผลรีวิวภาพรวม

แอปทำงานแบบเก็บข้อมูลในเครื่องก่อน มีสามเส้นทางหลัก: SOS ที่ส่งต่อผ่านเครื่องใกล้ตัว, แชตข้อความส่วนตัวแบบ Nearby เชื่อมตรง และการซิงก์/แชต Cloud ผ่าน Firebase ผู้ใช้รายงานแล้วว่าการเชื่อมต่อสองเครื่อง การส่งข้อความออฟไลน์ และการเปลี่ยนบัญชี Google บนเครื่องเดิมทำงานได้

การรีวิวครั้งนี้อ่านโค้ดปัจจุบัน Schema และหลักฐานทดสอบเดิม ไม่ได้รันชุดทดสอบแอปใหม่หรือทดสอบ Cloud production ใหม่ จึงไม่ตีความผลของสองเครื่องว่าเป็นหลักฐานความทนทานภาคสนามทุกกรณี โค้ดปัจจุบันเป็นหลักเมื่อเอกสารแผนรุ่นเก่าระบุขอบเขตต่างกัน

| ระบบ | พฤติกรรมที่มีแล้ว | ขอบเขตที่ต้องอธิบาย |
|---|---|---|
| โปรไฟล์ | ชื่อ สถานะพร้อมช่วยเหลือ และปุ่ม saved/dirty | บันทึกแล้วหมายถึงเก็บในเครื่อง; สถานะผู้ช่วยเหลือระบุเอง |
| SOS | สร้าง ปิด ซ่อน แนบพิกัด รับและส่งต่อ revision | ปิดคำขอไม่ใช่หลักฐานว่าหน่วยงานรับเรื่องหรือช่วยเหลือสำเร็จ |
| Nearby | ค้นหาและยืนยันการเชื่อมต่อ ส่ง SOS และแชต | ต้องมี Bluetooth/Wi-Fi และสิทธิ์ที่เหมาะสม; ไม่ต้องมีอินเทอร์เน็ต |
| แชตออฟไลน์ | แตะ SOS เปิดห้องตาม originNodeId มีคิวและ ACK | ส่งตรงเฉพาะคู่สนทนาที่เชื่อมต่อ; ยังไม่มีไฟล์หรือแชตหลายทอด |
| Auth | Google sign-in/sign-out แยกพื้นที่ข้อมูลต่อบัญชี | ต้องปิด SOS ของบัญชีปัจจุบันก่อนเปลี่ยน; ประวัติเดิมอยู่บนเครื่องเดิม |
| Cloud SOS | ส่งโปรไฟล์/SOS พร้อม revision และการลองใหม่ | ไม่ใช่ระบบดึงประวัติ SOS ทั้งหมดกลับมาเมื่อเปลี่ยนโทรศัพท์ |
| Cloud chat | ห้องสองบัญชี รหัสเชิญ ข้อความ ไฟล์แนบ ค้นหาในเครื่อง | แยกจากห้อง Nearby; ไม่มี read receipt ข้ามเครื่องและไม่มี push เมื่อปิดแอป |
| ตั้งค่า | สถานะเครื่อง Nearby ตัวกรอง SOS คิว ทางลัดระบบ คู่มือ | การแสดงผลจำร่วมกันทุกบัญชี; ทางลัด Android ไม่ใช่การเพิ่ม backend แจ้งเตือน |

## 2. สถาปัตยกรรมที่ใช้อยู่จริง

MainActivity และ Compose UI เรียกบริการที่ AppGraph/LocalSession ประกอบขึ้นโดยตรง Room เป็นข้อมูลถาวรที่ UI สังเกตผ่าน Flow ส่วน SosRepository จัดการโปรไฟล์/SOS, NearbyRelay จัดการ transport ใกล้ตัว, DirectChatService จัดการแชตตรง และ ChatService จัดการ Cloud chat WorkManager เรียกงานซิงก์เมื่อเครือข่ายพร้อม

โครงสร้างนี้ยังไม่ใช่การแยกหน้าจอด้วย ViewModel/Hilt/Navigation Compose ตามแผนสถาปัตยกรรมบางฉบับ แม้มี dependency lifecycle-viewmodel-compose ก็ไม่ควรสรุปว่าใช้ MVVM ครบแล้ว

### เส้นทาง SOS

ผู้ใช้บันทึก → ลงลายเซ็น → transaction เก็บ messages + outbox → ส่ง Nearby ให้ peer ที่ยืนยันแล้ว → ผู้รับตรวจลายเซ็น/เวลา/revision → เก็บ Room → ตอบ ACK ข้อมูลที่ยังอยู่ใน TTL และมี hops เหลือสามารถส่งต่อได้ ปิดคำขอด้วย revision ใหม่และซ่อนด้วย tombstone เพื่อไม่ให้ข้อมูลเก่าทำให้คำขอกลับมาเปิด

### เส้นทางแชตออฟไลน์

แตะ SOS → อ่าน originNodeId → เปิด direct_rooms → บันทึก MESSAGE ลง direct_messages → ส่งเมื่อมี connection ที่พิสูจน์ nodeId ตรงผู้รับ → ผู้รับ commit Room → ACK ที่ผูกกับ digest ของข้อความ → ผู้ส่งตั้ง delivered การตรวจ Challenge/PROOF ทำระดับ connection และอาจสำเร็จก่อนผู้ใช้เปิดห้องแล้ว ลำดับในสไลด์แสดงเงื่อนไขการส่ง ไม่ได้บังคับให้ handshake เกิดหลังพิมพ์ข้อความทุกครั้ง

การเปิดห้องและเก็บคิวทำได้แม้ต้นทางยังไม่ได้เชื่อมตรงอยู่ในขณะนั้น แต่ข้อความจะรอจนเชื่อมถึงต้นทางโดยตรง SOS ที่รับผ่านเครื่องส่งต่อจึงไม่ได้ทำให้แชตส่งผ่านเครื่องส่งต่อโดยอัตโนมัติ

### บัญชีและข้อมูล

AccountWorkspaces เก็บ mapping จาก hash ของ Firebase UID ไป workspace ID ใน SharedPreferences แต่ละ workspace มีไฟล์ Room และ Keystore alias ของตนเอง บัญชีที่กลับเข้าใช้จะเปิดพื้นที่เดิม ส่วนบัญชีใหม่สามารถรับช่วงข้อมูล guest ตามเงื่อนไขในโค้ด เมื่อรับช่วงแล้วระบบสร้างพื้นที่ guest ใหม่ ฐานข้อมูล legacy sosapp.db ยังเก็บไว้และมี migration 1→2→3

เมื่อเปลี่ยนบัญชี AppGraph หยุด Nearby/listener/session เก่าและเปิด session ใหม่ กุญแจของแต่ละบัญชีทำให้ตัวตน nodeId เปลี่ยนไปตาม workspace การล้างข้อมูลแอป ถอนติดตั้ง หรือย้ายโทรศัพท์จึงไม่เท่ากับการสลับบัญชีบนเครื่องเดิม และยังไม่มีการกู้ประวัติ SOS/แชตออฟไลน์ครบชุดจาก Cloud

## 3. API และ SDK ปัจจุบัน

ตารางนี้อ้างอิง dependency และการเรียกใช้ใน workspace ไม่ใช่คำแนะนำให้อัปเกรดไปเวอร์ชันล่าสุด

| API / SDK | รุ่นที่ประกาศใน build | การใช้งาน |
|---|---|---|
| Android / Kotlin / Jetpack Compose Material 3 | minSdk 26, target/compileSdk 36; Compose BOM 2025.02.00 | UI, lifecycle และสิทธิ์ระบบ |
| Room / SQLite | 2.8.5 | ฐานข้อมูลถาวรต่อ workspace, transaction, Flow และ migration |
| WorkManager | 2.10.1 | durable queue และ retry งาน Cloud เมื่อมีเครือข่าย |
| Nearby Connections | play-services-nearby 19.3.0 | discovery, P2P_CLUSTER, connection และ byte payload |
| Credential Manager / Google ID | 1.5.0 / 1.1.1 | เลือก Google และล้าง credential state เมื่อออกจากบัญชี |
| Firebase Auth / Firestore / Storage | Firebase BOM 34.19.0 | UID, เอกสารและ listener, transaction, ไฟล์แนบ |
| Coroutines / Serialization | 1.10.2 / 1.8.1 | งาน asynchronous และ JSON protocol |
| LocationManager / GNSS | Android API | พิกัดจากอุปกรณ์ ไม่พบ Maps/geocoding API ในเส้นทางนี้ |
| Android Keystore / Java crypto | Android API | EC P-256, SHA256withECDSA และ SHA-256 fingerprint |

ไม่มี REST API, Cloud Functions หรือบริการ push ของแอปเองในโค้ดที่ตรวจ Firestore ใช้ memory cache ของ SDK ขณะที่ Room เป็นชั้นเก็บข้อมูลถาวรของแอป

## 4. ข้อเสนอแก้ไขตามลำดับความสำคัญ

### ลำดับ 1 — พื้นที่เต็มทำให้รับข้อมูลใหม่ไม่ได้

เมื่อ messages รวมถึง 5,000 แถว SosRepository.receive ปฏิเสธ SOS ใหม่ที่ยังไม่มีในฐานข้อมูล ส่วนการอัปเดตแถวเดิมยังผ่านเงื่อนไขนี้ได้ ขีดจำกัดไม่ได้ครอบการสร้าง SOS ของเจ้าของทุกเส้นทาง สำหรับ direct_messages จำกัด 10,000 แถวทั้งส่งและรับ โดยนับประวัติเดิมด้วย การซ่อน SOS เก็บ tombstone จึงไม่ได้คืนพื้นที่แถว และไม่พบงาน cleanup อัตโนมัติที่นำ helper ไปใช้งาน

**ผลกระทบ:** เครื่องที่ใช้นานอาจหยุดรับคำขอหรือส่ง/รับแชต แม้การเชื่อมต่อยังปกติ

**ข้อเสนอ:** เพิ่มตัวเลขพื้นที่และคำอธิบายในตั้งค่า กำหนด retention และการล้างที่รักษา tombstone/หลักฐาน dedup ตามช่วงที่ protocol ต้องใช้ แยกประวัติจากคิวรอส่ง พร้อมทดสอบขอบเขต 4,999/5,000 และ 9,999/10,000 แถว รวมถึงการรับ revision เก่าหลัง cleanup

### ลำดับ 2 — การเปลี่ยนบัญชีอาจรอ Cloud นาน

ChatService.flush ถือ cloud.accountGate ครอบการส่ง pending ทั้ง batch แม้มี timeout 90 วินาทีต่อข้อความ ส่วน createRoom/joinRoom/loadOlder/download บางเส้นทางรอ network โดยไม่มี timeout เฉพาะ ขณะที่การเปลี่ยนบัญชีต้องใช้ gate เดียวกัน

**ผลกระทบที่คาดจากโค้ด:** การสลับบัญชีอาจช้าขณะคิวกำลังส่งหรือเครือข่ายติดขัด ยังไม่ได้วัดอาการด้วย load test ในรอบนี้ และไม่ควรนำ 50 × 90 วินาทีไปอ้างเป็นเวลารอจริง เพราะ retry บางกรณีออกจาก loop ก่อน

**ข้อเสนอ:** ลดช่วง critical section ให้ตรวจและตรึง session/UID อย่างปลอดภัย กำหนด timeout/cancellation ให้ครบทุก network operation และทดสอบ sign-out ระหว่าง upload, reconnect และ auth เปลี่ยน เพื่อไม่ให้การลด lock ทำให้ข้อมูลข้ามบัญชี

### ลำดับ 3 — การแจ้งเตือนและการดูแลข้อมูล

ปัจจุบันมี badge/in-app unread และ notification ของ foreground service แต่ยังไม่มี push สำหรับข้อความใหม่ขณะปิดแอป ควรออกแบบแจ้งเตือน Cloud และพฤติกรรม Nearby ให้เข้ากับ lifecycle พร้อมระบุความหมายสถานะส่งให้ตรงหลักฐาน เพิ่มนโยบาย retention/cache และการส่งออกหรือกู้ข้อมูลที่ผู้ใช้เลือกได้ก่อนทำฟีเจอร์ลบประวัติ

### ลำดับ 4 — ความพร้อมก่อนขยายกลุ่มใช้งาน

APK ที่ส่งมอบล่าสุดเป็น debug build ควรเตรียม release signing และการติดตาม crash/performance รวมถึงทดสอบหลายเครื่อง เครือข่ายขาดช่วง ระยะทาง การปิดจอ แบตเตอรี่หลายชั่วโมง และการส่งไฟล์ระหว่าง Google สองบัญชีจริง การทดสอบนี้ต้องแยกหลักฐานจาก Emulator หรือการเข้าถึง bucket ด้วยสิทธิ์ IAM

### ลำดับ 5 — ดูแลโค้ดและเอกสารให้สอดคล้อง

แยกการจัดการ state ของแต่ละหน้าจอออกจาก MainActivity ตามความจำเป็น รักษา AppGraph/session boundary ที่ใช้แยกบัญชี และปรับเอกสารแผนให้ระบุสิ่งที่มีจริงเทียบกับ roadmap ไม่ควรเพิ่ม dependency เพื่อให้ตรงชื่อสถาปัตยกรรมเพียงอย่างเดียว

## 5. ความหมายของสถานะและขอบเขตความเชื่อถือ

| คำหรือค่า | ความหมาย |
|---|---|
| บันทึกโปรไฟล์แล้ว | ข้อมูลตรงกับที่บันทึกใน Room ไม่ได้ยืนยัน Cloud ซิงก์เสร็จ |
| SOS Pending | บันทึกในเครื่องแล้ว ยังไม่มี ACK ที่เพียงพอสำหรับ revision ปัจจุบัน |
| SOS Sent | peer ยืนยันการเก็บ revision นั้น ไม่ใช่เจ้าหน้าที่รับเรื่อง |
| SOS Synced | Cloud ยืนยัน revision |
| direct delivered | ACK จากคู่สนทนาตาม digest หลังเก็บข้อความ |
| Cloud chat SYNCED | เซิร์ฟเวอร์เก็บเอกสารและยืนยัน serverAt |
| seen | สถานะเปิดอ่านเฉพาะเครื่องนี้ ไม่มี read receipt ส่งให้คู่สนทนา |
| ลายเซ็น / nodeId | พิสูจน์ความสอดคล้องกับกุญแจ ไม่ยืนยันชื่อจริงหรืออาชีพ |
| rescuer | ผู้ใช้ระบุความพร้อมช่วยเหลือเอง |

SOS และพิกัดที่แนบมีไว้เผยแพร่ต่อ peer ที่เกี่ยวข้อง แชตตรงใช้ Nearby connection และ packet ที่ลงลายเซ็น ส่วน Cloud ใช้ Auth และ member rules ยังไม่ได้เป็นระบบ E2EE ของ Cloud chat และไม่มีแชตหลายทอดแบบ E2EE การรีวิวนี้ไม่ได้เป็น penetration test หรือการรับรองจากผู้ตรวจภายนอก

## 6. หลักฐานการทดสอบที่ใช้อ้างอิง

| หลักฐาน | สิ่งที่ยืนยันได้ | ขอบเขต |
|---|---|---|
| ผู้ใช้รายงานในบทสนทนา | สองเครื่องเชื่อมต่อและส่งแชตออฟไลน์ได้; สลับ Google บนเครื่องเดิมได้ | ไม่มี log ภาคสนามใหม่ที่วัดทุกเงื่อนไข |
| Auth 0.5.0 RESULTS | Android tests 13 กรณี และ JVM tests 5 กรณีผ่าน | ผลของรอบนั้น |
| UX/settings 0.6.0 RESULTS | UI tests 5 กรณีผ่าน; layout สองกรณีรันซ้ำเพื่อเก็บภาพ; lint 0 errors/29 warnings | ไม่บวก layout ที่ซ้ำเป็น test ใหม่ |
| เอกสาร Cloud/Storage | มีการตั้ง Storage และทดสอบ upload/download/compare/delete ด้วย CLI/IAM | แยกจาก member rules Emulator และการส่งไฟล์จริงระหว่างสองผู้ใช้ |

ภาพหน้าจอในสไลด์นำจากชุด verification โดยใช้ข้อมูลจำลอง ไม่ใช่ข้อมูลคำขอฉุกเฉินจริง รอบนี้ตรวจเอกสารและงานนำเสนอ ไม่ได้รันทดสอบแอปซ้ำ

## 7. สคริปต์พูดตามสไลด์

ใช้ข้อความต่อไปนี้เป็นบทพูด ตั้งแต่เปิดเรื่องไปจนถึงสรุปงานถัดไป สามารถเปลี่ยนคำลงท้ายตามผู้บรรยาย

### สไลด์ 01 — SOSAppPro ภาพรวมระบบและ Schema

วันนี้จะพาชม SOSAppPro รุ่น 0.6.0 ซึ่งเป็นแอป Android สำหรับบันทึกคำขอความช่วยเหลือและสื่อสารเมื่อไม่มีอินเทอร์เน็ต หลักการคือเก็บข้อมูลในเครื่องก่อน แล้วใช้การเชื่อมต่อใกล้ตัวหรือ Cloud ตามสภาพเครือข่าย การนำเสนอนี้ครอบคลุมสิ่งที่ผู้ใช้ทำได้ เส้นทางข้อมูล โครงสร้างฐานข้อมูล และประเด็นที่ควรทำต่อก่อนขยายการใช้งาน ผลที่กล่าวถึงมาจากโค้ดใน workspace เอกสารผลทดสอบเดิม และรายงานการทดสอบจริงของผู้ใช้ ณ วันที่ 8 ตุลาคม 2026

แหล่งตรวจสอบ: [build.gradle.kts](C:/Users/gtsgr/SOSAppPro/app/build.gradle.kts) · [README.md](C:/Users/gtsgr/SOSAppPro/README.md) · [SETTINGS_TH.md](C:/Users/gtsgr/SOSAppPro/docs/SETTINGS_TH.md)

### สไลด์ 02 — ขอบเขตที่ใช้งานได้ในปัจจุบัน

ผู้ใช้สามารถสร้างโปรไฟล์ เปิดหรือปิด SOS แนบพิกัด และรับคำขอจากเครื่องใกล้ตัวได้โดยไม่ต้องเข้าสู่บัญชี Google เมื่อแตะ SOS ที่ได้รับ จะเปิดแชตส่วนตัวกับตัวตนของเครื่องต้นทาง ส่วนบัญชี Google ใช้กับ Cloud และการแบ่งพื้นที่ข้อมูลบนเครื่องเดียวกัน ผู้ใช้ยืนยันแล้วว่าทดสอบเชื่อมต่อ ส่งแชตออฟไลน์ และเปลี่ยนบัญชีจริงได้ ด้านแชต Cloud และไฟล์แนบมีโค้ดและหลักฐานการทดสอบแยกกัน แต่ไม่ได้ใช้คำยืนยันนี้แทนการทดสอบส่งไฟล์ด้วย Google สองบัญชีจริงทุกกรณี ระบบยังอยู่ในรูปแบบ prototype และ APK ที่ส่งมอบเป็น debug build

แหล่งตรวจสอบ: [MainActivity.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/MainActivity.kt) · [OFFLINE_CHAT_TH.md](C:/Users/gtsgr/SOSAppPro/docs/OFFLINE_CHAT_TH.md) · [CHAT_INTEGRATIONS_TH.md](C:/Users/gtsgr/SOSAppPro/docs/CHAT_INTEGRATIONS_TH.md) · [SETTINGS_TH.md](C:/Users/gtsgr/SOSAppPro/docs/SETTINGS_TH.md)

### สไลด์ 03 — หน้าจอที่ผู้ใช้เห็น

แอปมีห้าแท็บ ได้แก่ ภาพรวม SOS คิวข้อมูล โปรไฟล์ และแชต รุ่นล่าสุดเพิ่มปุ่มเฟืองสำหรับหน้าตั้งค่า การ์ด SOS ที่ปิดแล้วใช้กากบาทสีเทาและข้อความปิดคำขอแล้ว ส่วนโปรไฟล์ที่ข้อมูลตรงกับที่บันทึกในเครื่องแสดงปุ่มสีเทาว่าบันทึกโปรไฟล์แล้ว หากแก้ชื่อหรือสถานะพร้อมช่วยเหลือ ปุ่มกลับเป็นสีเขียว การแสดงว่าบันทึกแล้วอิงผลบันทึกใน Room และแยกจากสถานะซิงก์ Cloud ภาพในสไลด์นี้มาจากชุดทดสอบหน้าจอ ใช้ข้อมูลจำลอง

แหล่งตรวจสอบ: [SosAppScreen.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/ui/SosAppScreen.kt) · [05-profile.png](C:/Users/gtsgr/SOSAppPro/output/verification/settings-060/05-profile.png) · [08-closed-sos.png](C:/Users/gtsgr/SOSAppPro/output/verification/settings-060/08-closed-sos.png)

### สไลด์ 04 — สถาปัตยกรรมของแอป

เริ่มจากหน้าจอ Compose ที่ MainActivity รับคำสั่งและแสดงข้อมูลผ่าน Flow ส่วน AppGraph เลือก LocalSession ของบัญชีปัจจุบัน ใน session มี SosRepository, DirectChatService, ChatService และ NearbyRelay ข้อมูลที่แสดงในหน้าจออิง Room สำหรับช่องทางใกล้ตัวใช้ Nearby Connections ผ่าน foreground service ส่วน Cloud ใช้ Firebase SDK โดย WorkManager ทำหน้าที่จัดคิวงานซิงก์เบื้องหลัง โค้ดปัจจุบันประกอบ dependency ด้วย AppGraph โดยตรง ยังไม่ได้ใช้ Hilt หรือ ViewModel แยกทุกหน้าอย่างที่เคยเสนอในเอกสารแผนแรก

แหล่งตรวจสอบ: [SOSApplication.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/SOSApplication.kt) · [MainActivity.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/MainActivity.kt) · [RelayService.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/relay/RelayService.kt) · [CloudSyncWorker.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/cloud/CloudSyncWorker.kt)

### สไลด์ 05 — เส้นทาง SOS ออฟไลน์

เมื่อผู้ใช้บันทึก SOS ระบบตรวจข้อความไม่เกิน 240 ตัวอักษร สร้าง revision ลงลายเซ็น และบันทึกข้อความกับ outbox ใน transaction เดียวกัน NearbyRelay เลือกข้อความที่ยังไม่หมดอายุและยังมี hop เหลือเพื่อส่งให้ peer ที่ยืนยันการเชื่อมต่อแล้ว ผู้รับตรวจลายเซ็น ตัวตนต้นทาง revision และอายุข้อความ ก่อนบันทึกลง Room จากนั้นจึงตอบ ACK ค่าเริ่มต้นอายุการส่งต่อคือ 24 ชั่วโมงและเริ่มด้วย 8 hops การปิดคำขอสร้าง revision ใหม่ และการซ่อนประวัติเก็บ tombstone เพื่อกันข้อความเก่ากลับมา โค้ดรองรับการส่งต่อ SOS หลายทอด แต่ยังไม่ควรใช้ผลทดสอบสองเครื่องแทนการทดสอบวิทยุจริงสามเครื่อง

แหล่งตรวจสอบ: [Protocol.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/domain/Protocol.kt) · [SosRepository.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/data/SosRepository.kt) · [NearbyRelay.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/relay/NearbyRelay.kt) · [Database.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/data/Database.kt)

### สไลด์ 06 — เส้นทางแชตส่วนตัวออฟไลน์

การแตะ SOS ใช้ originNodeId จากข้อความที่ลงลายเซ็นเป็นรหัสคู่สนทนา ไม่ใช้ชื่อที่แสดงเป็นตัวตน ก่อนส่งแชต แต่ละเครื่องพิสูจน์กุญแจผ่าน challenge และผูกผลกับการเชื่อมต่อ Nearby ปัจจุบัน ข้อความที่พิมพ์จะอยู่ใน direct_messages ก่อน เมื่อเชื่อมกับ nodeId ที่ตรงกันจึงส่งเฉพาะเครื่องนั้น ผู้รับบันทึกแล้วส่ง ACK ที่ลงลายเซ็นและมี digest ตรงกับข้อความ ถ้า ACK หาย ผู้ส่งลองซ้ำและผู้รับไม่สร้างแถวซ้ำ แชตรองรับข้อความไม่เกิน 2,000 ตัวอักษรและส่งตรงเท่านั้น ยังไม่มีไฟล์แนบหรือแชตผ่านเครื่องตัวกลางในช่องทางนี้

แหล่งตรวจสอบ: [DirectChatService.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/DirectChatService.kt) · [DirectChatLink.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/DirectChatLink.kt) · [DirectProtocol.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/DirectProtocol.kt)

### สไลด์ 07 — การแยกข้อมูลเมื่อเปลี่ยนบัญชี

บัญชีแต่ละบัญชีมีพื้นที่ข้อมูลบนเครื่องเป็นของตนเอง AccountWorkspaces จับคู่ Firebase UID ที่ hash แล้วกับ workspace ID จากนั้นเลือกฐานข้อมูลและ Android Keystore alias ของ workspace นั้น การเข้าสู่บัญชีใหม่ครั้งแรกสามารถรับข้อมูล guest ปัจจุบันได้ ส่วนการกลับเข้าบัญชีที่เคยใช้จะเปิดฐานเดิม ระบบต้องปิด SOS ก่อนเปลี่ยนบัญชี และหยุด Nearby กับ listener ของบัญชีเก่า คิวเดิมยังอยู่ในฐานของเจ้าของและรอจนกลับมาใช้บัญชีนั้น การกลับบัญชีเดิมในเครื่องเดียวกันจึงต่างจากการย้ายโทรศัพท์ เพราะระบบยังไม่มีการกู้ประวัติออฟไลน์ทั้งหมดจาก Cloud

แหล่งตรวจสอบ: [AccountWorkspaces.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/data/AccountWorkspaces.kt) · [SOSApplication.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/SOSApplication.kt) · [AUTH_ACCOUNTS_TH.md](C:/Users/gtsgr/SOSAppPro/docs/AUTH_ACCOUNTS_TH.md)

### สไลด์ 08 — Room Schema: โปรไฟล์และ SOS

ฐาน Room ปัจจุบันเป็น schema version 3 ในแต่ละ workspace ตาราง users มีผู้ใช้หนึ่งแถว slot เท่ากับ 1 ตาราง messages เก็บ SOS ทั้งของเราและที่ได้รับจากคนอื่น จึงใช้ mine แยกความเป็นเจ้าของ ตาราง outbox ใช้ key ตามชนิดและรหัสข้อมูล โดย entityId อ้างถึง localUuid สำหรับ USER หรือ message id สำหรับ MESSAGE ส่วน peer_receipts มี composite key ตามข้อความ revision และ peer เส้นในแผนภาพนี้เป็นความสัมพันธ์ที่โค้ดบังคับใช้ ไม่ใช่ foreign key constraints ของ Room เพราะ entity ปัจจุบันยังไม่ได้ประกาศ foreignKeys รายละเอียดทุก field อยู่ในเอกสารประกอบ

แหล่งตรวจสอบ: [Database.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/data/Database.kt) · [SosRepository.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/data/SosRepository.kt) · [3.json](C:/Users/gtsgr/SOSAppPro/app/schemas/com.sosapppro.data.SosDatabase/3.json)

### สไลด์ 09 — Room Schema: แชตสองช่องทาง

ข้อมูลแชต Cloud และแชต Nearby แยกคนละคู่ตาราง Cloud ใช้ chat_rooms และ chat_messages โดย primary key มี accountUid ร่วมกับ id ข้อความใช้ roomId เชื่อมกับห้อง ส่วน Nearby ใช้ direct_rooms ซึ่งมี nodeId ของคู่สนทนาเป็น primary key และ direct_messages ที่เชื่อมด้วย peerNodeId ทั้งสองช่องทางเก็บคิวส่งในแถวข้อความเอง จึงไม่ต้องมี chat_outbox เพิ่ม delivered ของ Nearby คือ ACK จากเครื่องผู้รับ ส่วน seen เป็นสถานะอ่านในเครื่อง ไม่มี read receipt ส่งให้อีกฝ่าย การแยกตารางนี้ยังหมายความว่าห้องสองช่องทางไม่ได้รวมประวัติอัตโนมัติ

แหล่งตรวจสอบ: [ChatDatabase.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/ChatDatabase.kt) · [DirectDatabase.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/DirectDatabase.kt) · [ChatService.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/ChatService.kt)

### สไลด์ 10 — Firebase Schema

Firestore เก็บโปรไฟล์ของแต่ละ local device ที่ users ตาม UID แล้วลงไปยัง devices ตาม localUuid ส่วน SOS อยู่ใน messages ใต้ device นี้และเจ้าของอ่านเขียนได้เท่านั้น ห้องแชต Cloud อยู่ที่ conversations ตาม roomId และมีสมาชิกหนึ่งหรือสองบัญชี ข้อความอยู่ใน subcollection messages ของห้อง ไฟล์แนบเก็บใน Storage path chat ตาม roomId senderUid และ messageId โดย Firestore เก็บ metadata และ storagePath การแยกตำแหน่งนี้ช่วยให้ Rules ตรวจเจ้าของกับสมาชิกห้องได้ โค้ดใช้ Firebase SDK เขียนตรง ยังไม่มี Cloud Functions ingest หรือ REST API ของแอปเอง

แหล่งตรวจสอบ: [CloudBackend.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/cloud/CloudBackend.kt) · [ChatService.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/ChatService.kt) · [firestore.rules](C:/Users/gtsgr/SOSAppPro/firestore.rules) · [storage.rules](C:/Users/gtsgr/SOSAppPro/storage.rules) · [firebase.json](C:/Users/gtsgr/SOSAppPro/firebase.json)

### สไลด์ 11 — การซิงก์ Cloud และไฟล์แนบ

CloudSyncWorker อ่าน outbox ของ session ปัจจุบัน ตรวจว่าบัญชีตรงกับเจ้าของ แล้วเขียน Firestore transaction ระบบบันทึก ACK หลังเซิร์ฟเวอร์ตอบและ revision ยังตรงกับรายการที่ส่ง จึงไม่ใช้ cache เป็นหลักฐานซิงก์สำเร็จ ส่วน ChatSyncWorker อ่านข้อความที่ PENDING อัปโหลดไฟล์ถ้ามี เขียนข้อความแบบไม่แก้ย้อนหลัง แล้วอ่าน serverAt กลับมายืนยัน listener ของ ChatService รับห้องและข้อความลง Room ไฟล์รองรับ JPG PNG WebP PDF และ TXT ไม่เกิน 10 MiB ต่อไฟล์ เอกสารบันทึกว่าตั้ง Storage และทดสอบไฟล์สังเคราะห์ด้วย IAM แล้ว แต่ยังแยกจากการทดสอบใช้งานจริงระหว่างผู้ใช้สองบัญชี

แหล่งตรวจสอบ: [CloudSyncWorker.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/cloud/CloudSyncWorker.kt) · [CloudBackend.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/cloud/CloudBackend.kt) · [ChatService.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/ChatService.kt) · [CHAT_INTEGRATIONS_TH.md](C:/Users/gtsgr/SOSAppPro/docs/CHAT_INTEGRATIONS_TH.md)

### สไลด์ 12 — ความหมายของสถานะการส่ง

สถานะส่งต้องอ่านตามหลักฐาน Pending ของ SOS หมายถึงข้อมูลอยู่ในเครื่อง Sent หมายถึง peer ที่เชื่อมต่อบันทึก revision นั้นแล้ว ส่วน Synced หมายถึง Cloud ยืนยันข้อมูล ช่องทางแชต Nearby ใช้ delivered จาก ACK ของผู้รับปลายทาง ขณะที่ Cloud chat ใช้ SYNCED จากเซิร์ฟเวอร์ซึ่งยังไม่ได้ยืนยันว่าอีกฝ่ายเปิดอ่าน ค่า seen ใช้ลดจำนวนข้อความที่ยังไม่อ่านเฉพาะเครื่องนี้ และการปิด SOS เป็นสถานะวงจรคำขอ ไม่ใช่หลักฐานว่ามีผู้ช่วยเหลือจัดการสำเร็จแล้ว การสาธิตควรชี้ความต่างเหล่านี้ทุกครั้ง

แหล่งตรวจสอบ: [SosAppScreen.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/ui/SosAppScreen.kt) · [DirectChatService.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/DirectChatService.kt) · [ChatDatabase.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/ChatDatabase.kt)

### สไลด์ 13 — API และ SDK ที่ใช้จริง

คำว่า API ในระบบนี้ส่วนใหญ่หมายถึง Android และ Firebase SDK Nearby Connections ทำ discovery การเชื่อมต่อและการส่ง payload โดยใช้ P2P_CLUSTER ส่วน Room เป็นฐานข้อมูลและ Flow ที่ UI สังเกต WorkManager จัดคิวเมื่อเครือข่ายพร้อม Credential Manager และ Firebase Auth ใช้เข้าสู่ Google และล้างสถานะเมื่อออกจากบัญชี Firestore ทำ transaction กับ listener และ Storage ใช้ไฟล์แนบ พิกัดมาจาก Android LocationManager และ GPS ไม่ใช่ Google Maps หรือบริการ geocoding กุญแจลายเซ็นอยู่ใน Android Keystore โดยใช้ EC P-256 และ SHA256withECDSA

แหล่งตรวจสอบ: [build.gradle.kts](C:/Users/gtsgr/SOSAppPro/app/build.gradle.kts) · [DeviceIdentity.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/data/DeviceIdentity.kt) · [GpsFix.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/data/GpsFix.kt) · [NearbyRelay.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/relay/NearbyRelay.kt) · [CloudBackend.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/cloud/CloudBackend.kt)

### สไลด์ 14 — ขอบเขตความปลอดภัย

ระบบลงลายเซ็นเพื่อพิสูจน์ว่าข้อความสอดคล้องกับกุญแจของต้นทาง และใช้ fingerprint เป็น nodeId การพิสูจน์นี้ไม่ได้ยืนยันชื่อบุคคล อาชีพ หรือสถานะเจ้าหน้าที่กู้ภัย ช่องพร้อมช่วยเหลือเป็นข้อมูลที่ผู้ใช้ระบุเอง SOS และพิกัดที่เลือกแนบมีไว้ส่งต่อให้ peer จึงควรอธิบายเรื่องการเปิดเผยข้อมูลให้ผู้ใช้เข้าใจ แชตตรงอาศัยการเชื่อมต่อ Nearby และลายเซ็นของ packet ส่วน Cloud จำกัดด้วย Auth และสมาชิกห้อง ยังไม่มีการออกแบบ E2EE สำหรับแชตผ่านหลายทอด และยังไม่มีหลักฐานการตรวจ security audit ภายนอก การรีวิวครั้งนี้เป็นการอ่านโค้ด ไม่ใช่ penetration test

แหล่งตรวจสอบ: [Protocol.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/domain/Protocol.kt) · [DirectProtocol.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/DirectProtocol.kt) · [SosAppScreen.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/ui/SosAppScreen.kt) · [firestore.rules](C:/Users/gtsgr/SOSAppPro/firestore.rules) · [storage.rules](C:/Users/gtsgr/SOSAppPro/storage.rules)

### สไลด์ 15 — การตั้งค่าและการดูแลเครื่อง

หน้าตั้งค่ารวมเครื่องมือที่ช่วยแก้ปัญหาหน้างาน เปิดปิดเครือข่ายใกล้ตัว ดู Bluetooth Wi-Fi GPS และสิทธิ์ พร้อมทางลัดไปหน้าตั้งค่าของ Android ผู้ใช้เลือกค่าเริ่มต้นให้แสดงเฉพาะ SOS ที่เปิดอยู่ได้ โดยค่านี้เก็บใน SharedPreferences และใช้ร่วมกันทุกบัญชีบนเครื่อง นอกจากนี้มีรายละเอียดคิว SOS กับโปรไฟล์ ปุ่มลองซิงก์ใหม่ การแจ้งเตือน แบตเตอรี่ และคู่มือที่อ่านออฟไลน์ได้ สถานะจะรีเฟรชเมื่อกลับเข้าแอปหรือกดตรวจอีกครั้ง หน้าตั้งค่าการแจ้งเตือนยังไม่ได้เพิ่มบริการ push ข้อความใหม่เมื่อปิดแอป

แหล่งตรวจสอบ: [SettingsScreen.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/ui/SettingsScreen.kt) · [AppPreferences.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/data/AppPreferences.kt) · [MainActivity.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/MainActivity.kt) · [settings-network.png](C:/Users/gtsgr/SOSAppPro/output/verification/settings-060/settings-network.png)

### สไลด์ 16 — หลักฐานการทำงานและขอบเขตทดสอบ

ผลทดสอบควรแยกตามรอบ รุ่น 0.5.0 มี Android instrumentation 13 กรณีและ unit test 5 กรณี ส่วนรุ่น 0.6.0 มี UI regression 5 กรณี และมีการรัน layout สองกรณีซ้ำเพื่อเก็บภาพ ไม่ควรนำทุกตัวเลขมาบวกเป็นจำนวนฟังก์ชันที่ไม่ซ้ำ Lint ของรุ่นล่าสุดไม่มี error และมี warning 29 รายการ อีกส่วนคือผู้ใช้รายงานว่าสองเครื่องเชื่อมและแชตออฟไลน์ได้ รวมถึงเปลี่ยน Google ในเครื่องเดิมได้แล้ว อย่างไรก็ตามยังต้องทดสอบหลายเครื่อง ระยะทาง เครือข่ายขาดช่วง แบตเตอรี่ระยะยาว และไฟล์ Cloud ด้วยบัญชีจริงก่อนสรุปความพร้อมภาคสนาม รอบรีวิวนี้ไม่ได้รันชุดทดสอบแอปใหม่

แหล่งตรวจสอบ: [RESULTS.md](C:/Users/gtsgr/SOSAppPro/output/verification/auth-050/RESULTS.md) · [RESULTS.md](C:/Users/gtsgr/SOSAppPro/output/verification/settings-060/RESULTS.md) · [SETTINGS_TH.md](C:/Users/gtsgr/SOSAppPro/docs/SETTINGS_TH.md)

### สไลด์ 17 — ประเด็นที่ควรปรับก่อนขยายการใช้

มีสามประเด็นหลักจากการอ่านโค้ด หนึ่ง การรับ SOS ใหม่เริ่มปฏิเสธเมื่อมีข้อความ 5,000 แถว และแชตตรงจำกัด 10,000 แถว แต่การซ่อนเป็นเพียง tombstone และยังไม่มีเครื่องมือล้างพื้นที่อย่างปลอดภัย สอง accountGate ครอบ Cloud chat ทั้ง batch และบางงานรอ network โดยไม่มี timeout เฉพาะ จึงควรทดสอบและลดระยะเวลาที่การเปลี่ยนบัญชีต้องรอ สาม แผนการดูแลระบบยังต้องมี release signing การติดตาม crash และนโยบาย retention หรือ recovery การเพิ่มแจ้งเตือนกับเครื่องมือจัดพื้นที่ควรทำก่อนฟีเจอร์กลุ่มใหญ่หรือแชตหลายทอด ส่วนข้อสังเกตเรื่องการรอ lock เป็นความเสี่ยงจากโค้ด ยังไม่ได้ทำ load test เพื่อวัดเวลาจริง

แหล่งตรวจสอบ: [SosRepository.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/data/SosRepository.kt) · [DirectChatService.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/DirectChatService.kt) · [ChatService.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/ChatService.kt) · [SOSApplication.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/SOSApplication.kt) · [Protocol.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/domain/Protocol.kt)

### สไลด์ 18 — ลำดับสาธิตและงานรอบถัดไป

สำหรับการสาธิต ให้เตรียมสองเครื่องที่ติดตั้งรุ่นเดียวกันและมีสิทธิ์พร้อม เริ่มจากปิดอินเทอร์เน็ต แต่เปิด Bluetooth และ Wi-Fi จากนั้นบันทึก SOS ที่เครื่อง A ยืนยันการเชื่อมต่อทั้งสองฝั่ง แล้วแตะการ์ดที่เครื่อง B เพื่อส่งข้อความตอบกลับ แสดงข้อความรอส่งและ ACK หลังบันทึก ปิด SOS แล้วตรวจไอคอนกากบาทบนเครื่องรับ ต่อด้วยแก้ชื่อโปรไฟล์เพื่อดูปุ่มเปลี่ยนจากบันทึกแล้วเป็นสีเขียว สำหรับการเปลี่ยนบัญชี ให้กลับมาเชื่อมอินเทอร์เน็ตและปิด SOS ก่อน แล้วสาธิต A ไป B และกลับ A ช่วงสุดท้ายเปิดหน้าตั้งค่าและเปลี่ยนตัวกรอง ขั้นต่อไปควรกำหนดการทดสอบภาคสนามและแก้ความเสี่ยงเรื่องพื้นที่กับคิว ก่อนขยายกลุ่มผู้ใช้

แหล่งตรวจสอบ: [OFFLINE_CHAT_TH.md](C:/Users/gtsgr/SOSAppPro/docs/OFFLINE_CHAT_TH.md) · [AUTH_ACCOUNTS_TH.md](C:/Users/gtsgr/SOSAppPro/docs/AUTH_ACCOUNTS_TH.md) · [SETTINGS_TH.md](C:/Users/gtsgr/SOSAppPro/docs/SETTINGS_TH.md)

## 8. สคริปต์สาธิตสองเครื่อง

เตรียมเครื่อง A และ B รุ่นแอปเดียวกัน อนุญาตสิทธิ์ เปิด Bluetooth/Wi-Fi และปิดอินเทอร์เน็ตให้เห็นชัด เตรียมข้อมูลตัวอย่างและไม่ใช้ข้อความฉุกเฉินจริง หากสาธิต Google sign-in ให้เปิดอินเทอร์เน็ตในช่วงนั้น

| ขั้น | การกระทำ | บทพูดและสิ่งที่ควรเห็น |
|---|---|---|
| 1 | เปิดเครือข่ายใกล้ตัวและยืนยันรหัสทั้งสองฝั่ง | “ทั้งสองเครื่องเชื่อมกันผ่าน Nearby โดยไม่ได้ใช้อินเทอร์เน็ต” |
| 2 | เครื่อง A บันทึก SOS ตัวอย่าง | “ข้อมูลเก็บในเครื่องก่อน เมื่อเครื่อง B รับแล้วจึงมี ACK” ตรวจชื่อ ข้อความ และสถานะ |
| 3 | เครื่อง B แตะ SOS ที่ได้รับ | “เราเริ่มแชตจากต้นทางคำขอนี้ได้ทันที” ตรวจเปิดห้องถูก nodeId |
| 4 | ส่งข้อความไปกลับ | “ส่งถึงหมายถึงอีกเครื่องเก็บข้อความแล้ว ยังไม่ได้เป็น read receipt” |
| 5 | เครื่อง A ปิด SOS | เครื่อง B ต้องเห็นปิดคำขอแล้วพร้อมกากบาทหลังรับ revision ใหม่ |
| 6 | แก้ชื่อหรือสถานะพร้อมช่วยเหลือ | ปุ่มเปลี่ยนเป็นเขียว กดบันทึกแล้วกลับสีเทาพร้อมข้อความบันทึกแล้ว |
| 7 | เปิดอินเทอร์เน็ต สลับบัญชี A → B → A | ปิด SOS ก่อนสลับ ตรวจข้อมูลแยก และประวัติ A กลับมา |
| 8 | เปิดตั้งค่าและเปลี่ยนตัวกรอง | กลับหน้าภาพรวม/เปิดหน้าจอใหม่เพื่อดูค่าที่จำไว้ |

หากต้องการสาธิตคิว ให้ปิด Nearby ชั่วคราว ส่งข้อความตัวอย่างให้เห็นรอส่ง แล้วเชื่อมกลับเพื่อดูการลองส่งและไม่มีข้อความซ้ำ แยกการทดสอบ Cloud file ไว้อีกช่วง โดยตรวจสมาชิกห้อง ไฟล์ที่รับ และบัญชีที่ไม่มีสิทธิ์

## 9. ภาคผนวก: Room schema 3 ครบทุกตาราง

ชนิดข้อมูลด้านล่างเป็น SQLite affinity ตาม exported schema; Boolean ใน Kotlin เก็บเป็น INTEGER ตารางทั้งหมดไม่มี foreign key constraint ที่ประกาศใน Room ความสัมพันธ์ในสไลด์จึงเป็นความสัมพันธ์ที่ application code ดูแล ไม่ใช่การรับรอง referential integrity โดยฐานข้อมูล

### `users`

Primary key: `slot`

| Field | SQLite | NULL ได้ | Key |
|---|---|---|---|
| `slot` | INTEGER | ไม่ได้ | PK |
| `localUuid` | TEXT | ไม่ได้ | — |
| `nodeId` | TEXT | ไม่ได้ | — |
| `displayName` | TEXT | ไม่ได้ | — |
| `cloudUid` | TEXT | ได้ | — |
| `revision` | INTEGER | ไม่ได้ | — |
| `syncedRevision` | INTEGER | ไม่ได้ | — |
| `rescuer` | INTEGER | ไม่ได้ | — |
| `deleted` | INTEGER | ไม่ได้ | — |
| `createdAt` | INTEGER | ไม่ได้ | — |
| `updatedAt` | INTEGER | ไม่ได้ | — |

Index เพิ่มเติม: ไม่มีนอกเหนือจาก primary key

### `messages`

Primary key: `id`

| Field | SQLite | NULL ได้ | Key |
|---|---|---|---|
| `id` | TEXT | ไม่ได้ | PK |
| `originNodeId` | TEXT | ไม่ได้ | — |
| `revision` | INTEGER | ไม่ได้ | — |
| `payload` | TEXT | ไม่ได้ | — |
| `mine` | INTEGER | ไม่ได้ | — |
| `active` | INTEGER | ไม่ได้ | — |
| `deleted` | INTEGER | ไม่ได้ | — |
| `createdAt` | INTEGER | ไม่ได้ | — |
| `updatedAt` | INTEGER | ไม่ได้ | — |
| `expiresAt` | INTEGER | ไม่ได้ | — |
| `hops` | INTEGER | ไม่ได้ | — |
| `peerAckRevision` | INTEGER | ไม่ได้ | — |
| `cloudAckRevision` | INTEGER | ไม่ได้ | — |

Index เพิ่มเติม: originNodeId; updatedAt

### `outbox`

Primary key: `key`

| Field | SQLite | NULL ได้ | Key |
|---|---|---|---|
| `key` | TEXT | ไม่ได้ | PK |
| `type` | TEXT | ไม่ได้ | — |
| `entityId` | TEXT | ไม่ได้ | — |
| `revision` | INTEGER | ไม่ได้ | — |
| `state` | TEXT | ไม่ได้ | — |
| `attempts` | INTEGER | ไม่ได้ | — |
| `errorCode` | TEXT | ได้ | — |

Index เพิ่มเติม: ไม่มีนอกเหนือจาก primary key

### `peer_receipts`

Primary key: `messageId` + `revision` + `peerId`

| Field | SQLite | NULL ได้ | Key |
|---|---|---|---|
| `messageId` | TEXT | ไม่ได้ | PK |
| `revision` | INTEGER | ไม่ได้ | PK |
| `peerId` | TEXT | ไม่ได้ | PK |
| `receivedAt` | INTEGER | ไม่ได้ | — |

Index เพิ่มเติม: ไม่มีนอกเหนือจาก primary key

### `chat_rooms`

Primary key: `accountUid` + `id`

| Field | SQLite | NULL ได้ | Key |
|---|---|---|---|
| `accountUid` | TEXT | ไม่ได้ | PK |
| `id` | TEXT | ไม่ได้ | PK |
| `title` | TEXT | ไม่ได้ | — |
| `ownerUid` | TEXT | ไม่ได้ | — |
| `memberCount` | INTEGER | ไม่ได้ | — |
| `createdAt` | INTEGER | ไม่ได้ | — |

Index เพิ่มเติม: ไม่มีนอกเหนือจาก primary key

### `chat_messages`

Primary key: `accountUid` + `id`

| Field | SQLite | NULL ได้ | Key |
|---|---|---|---|
| `accountUid` | TEXT | ไม่ได้ | PK |
| `id` | TEXT | ไม่ได้ | PK |
| `roomId` | TEXT | ไม่ได้ | — |
| `senderUid` | TEXT | ไม่ได้ | — |
| `senderName` | TEXT | ไม่ได้ | — |
| `text` | TEXT | ไม่ได้ | — |
| `createdAt` | INTEGER | ไม่ได้ | — |
| `serverAt` | INTEGER | ไม่ได้ | — |
| `fileName` | TEXT | ไม่ได้ | — |
| `mime` | TEXT | ไม่ได้ | — |
| `bytes` | INTEGER | ไม่ได้ | — |
| `localPath` | TEXT | ไม่ได้ | — |
| `storagePath` | TEXT | ไม่ได้ | — |
| `state` | TEXT | ไม่ได้ | — |
| `error` | TEXT | ไม่ได้ | — |
| `seen` | INTEGER | ไม่ได้ | — |

Index เพิ่มเติม: accountUid, roomId, createdAt

### `direct_rooms`

Primary key: `nodeId`

| Field | SQLite | NULL ได้ | Key |
|---|---|---|---|
| `nodeId` | TEXT | ไม่ได้ | PK |
| `name` | TEXT | ไม่ได้ | — |
| `updatedAt` | INTEGER | ไม่ได้ | — |

Index เพิ่มเติม: ไม่มีนอกเหนือจาก primary key

### `direct_messages`

Primary key: `id`

| Field | SQLite | NULL ได้ | Key |
|---|---|---|---|
| `id` | TEXT | ไม่ได้ | PK |
| `peerNodeId` | TEXT | ไม่ได้ | — |
| `text` | TEXT | ไม่ได้ | — |
| `createdAt` | INTEGER | ไม่ได้ | — |
| `receivedAt` | INTEGER | ไม่ได้ | — |
| `mine` | INTEGER | ไม่ได้ | — |
| `payload` | TEXT | ไม่ได้ | — |
| `delivered` | INTEGER | ไม่ได้ | — |
| `seen` | INTEGER | ไม่ได้ | — |

Index เพิ่มเติม: peerNodeId, receivedAt

### ความสัมพันธ์ที่โค้ดดูแล

- `users` มีหนึ่งโปรไฟล์ใน workspace (`slot = 1`); `messages.mine` แยกคำขอเจ้าของกับที่รับมา
- `outbox.type = USER` ใช้ entityId อ้าง localUuid; `MESSAGE` อ้าง message id พร้อม revision
- `peer_receipts.messageId` เชื่อมกับ messages พร้อม revision และ peerId
- `chat_messages.accountUid + roomId` เชื่อมกับ `chat_rooms.accountUid + id`
- `direct_messages.peerNodeId` เชื่อมกับ `direct_rooms.nodeId`
- `chat_messages` และ `direct_messages` เก็บ state ของคิวในแถวข้อความเอง

Migration 1→2 เพิ่ม Cloud chat; 2→3 เพิ่ม direct chat โดยรักษาข้อมูลเดิม ไม่มี fallbackToDestructiveMigration ในตัวเปิดฐานข้อมูลที่ตรวจ

## 10. ภาคผนวก: Cloud schema และข้อจำกัด protocol

| Path | Fields ที่ใช้งาน |
|---|---|
| `users/{uid}/devices/{localUuid}` | ownerUid, localUuid, nodeId, displayName, rescuer, deleted, revision, createdAt, updatedAt, serverUpdatedAt |
| `users/{uid}/devices/{localUuid}/messages/{id}` | id, localUuid, ownerUid, nodeId, payload, revision, active, deleted, createdAt, updatedAt, serverUpdatedAt |
| `conversations/{roomId}` | ownerUid, memberUids, title, createdAt |
| `conversations/{roomId}/messages/{messageId}` | senderUid, senderName, text, createdAt, serverAt, fileName, mime, bytes, storagePath |
| Storage `chat/{roomId}/{senderUid}/{messageId}` | binary object พร้อม metadata MIME/size |

`users/{uid}` ในแผนผังแสดงตำแหน่ง parent path ไม่ได้หมายความว่ามี schema เอกสารผู้ใช้ระดับนั้นครบชุด ห้อง Cloud มีสมาชิกสูงสุดสอง UID ข้อความและไฟล์ที่ส่งแล้วใช้กติกา immutable/idempotent ตาม rules และโค้ดส่งซ้ำ

| ข้อจำกัด | ค่าปัจจุบัน |
|---|---|
| ชื่อที่แสดง | ไม่เกิน 40 ตัวอักษรตาม String.length |
| SOS text | ไม่เกิน 240 ตัวอักษรตาม String.length |
| SOS TTL | สูงสุด 24 ชั่วโมง; เริ่มต้น 8 hops |
| เวลาต้นทาง | receive ยอมเวลาล่วงหน้าไม่เกิน 10 นาที และต้องยังไม่หมดอายุ |
| revision | 1 ถึง 1,000,000; รับอัปเดตตามกติกา monotonic |
| Direct / Cloud text | ไม่เกิน 2,000 ตัวอักษรตาม String.length |
| Direct packet | CHAT_V1, PROOF / MESSAGE / ACK, protocol 1 |
| ไฟล์ Cloud | JPG / PNG / WebP / PDF / TXT ไม่เกิน 10,485,760 bytes (10 MiB; UI ใช้คำว่า 10 MB) |
| Cloud history | listener ล่าสุด 100 ข้อความต่อห้อง และโหลดก่อนหน้าเป็นหน้าได้ |
| การค้นหา | ค้นจากข้อมูลที่โหลดเก็บในเครื่องแล้ว |
| GPS | ใช้พิกัดล่าสุดอายุไม่เกิน 5 นาที หรือรอ fresh fix สูงสุดประมาณ 15 วินาที |

ค่า String.length ของ Kotlin นับหน่วย UTF-16 จึงอาจไม่ตรงจำนวนอักขระที่ผู้ใช้มองเห็น โดยเฉพาะ emoji บางชนิด

## 11. แหล่งอ้างอิงหลักและสถานะเอกสาร

แผน PROJECT_PLAN_TH.md ใช้อ่านเจตนารมณ์และ roadmap แต่ข้อสรุปสภาพปัจจุบันยึด implementation เป็นหลัก เอกสาร CHAT_INTEGRATIONS_TH.md มีทั้งข้อความประวัติรุ่น 0.3.1 และอัปเดต Storage วันที่ 8 ตุลาคม 2026 ข้อความเก่าว่าไม่มี Nearby chat จึงไม่ใช่สถานะของ 0.6.0

ตำแหน่งอ้างอิงต่อไปนี้เป็นไฟล์ใน workspace ที่ใช้รีวิว และอาจเปลี่ยนตามการพัฒนารอบถัดไป:
- [README.md](C:/Users/gtsgr/SOSAppPro/README.md)
- [app/build.gradle.kts](C:/Users/gtsgr/SOSAppPro/app/build.gradle.kts)
- [app/schemas/com.sosapppro.data.SosDatabase/3.json](C:/Users/gtsgr/SOSAppPro/app/schemas/com.sosapppro.data.SosDatabase/3.json)
- [app/src/main/java/com/sosapppro/MainActivity.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/MainActivity.kt)
- [app/src/main/java/com/sosapppro/SOSApplication.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/SOSApplication.kt)
- [app/src/main/java/com/sosapppro/chat/ChatDatabase.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/ChatDatabase.kt)
- [app/src/main/java/com/sosapppro/chat/ChatService.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/ChatService.kt)
- [app/src/main/java/com/sosapppro/chat/DirectChatLink.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/DirectChatLink.kt)
- [app/src/main/java/com/sosapppro/chat/DirectChatService.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/DirectChatService.kt)
- [app/src/main/java/com/sosapppro/chat/DirectDatabase.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/DirectDatabase.kt)
- [app/src/main/java/com/sosapppro/chat/DirectProtocol.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/chat/DirectProtocol.kt)
- [app/src/main/java/com/sosapppro/cloud/CloudBackend.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/cloud/CloudBackend.kt)
- [app/src/main/java/com/sosapppro/cloud/CloudSyncWorker.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/cloud/CloudSyncWorker.kt)
- [app/src/main/java/com/sosapppro/data/AccountWorkspaces.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/data/AccountWorkspaces.kt)
- [app/src/main/java/com/sosapppro/data/AppPreferences.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/data/AppPreferences.kt)
- [app/src/main/java/com/sosapppro/data/Database.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/data/Database.kt)
- [app/src/main/java/com/sosapppro/data/DeviceIdentity.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/data/DeviceIdentity.kt)
- [app/src/main/java/com/sosapppro/data/GpsFix.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/data/GpsFix.kt)
- [app/src/main/java/com/sosapppro/data/SosRepository.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/data/SosRepository.kt)
- [app/src/main/java/com/sosapppro/domain/Protocol.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/domain/Protocol.kt)
- [app/src/main/java/com/sosapppro/relay/NearbyRelay.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/relay/NearbyRelay.kt)
- [app/src/main/java/com/sosapppro/relay/RelayService.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/relay/RelayService.kt)
- [app/src/main/java/com/sosapppro/ui/SettingsScreen.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/ui/SettingsScreen.kt)
- [app/src/main/java/com/sosapppro/ui/SosAppScreen.kt](C:/Users/gtsgr/SOSAppPro/app/src/main/java/com/sosapppro/ui/SosAppScreen.kt)
- [docs/AUTH_ACCOUNTS_TH.md](C:/Users/gtsgr/SOSAppPro/docs/AUTH_ACCOUNTS_TH.md)
- [docs/CHAT_INTEGRATIONS_TH.md](C:/Users/gtsgr/SOSAppPro/docs/CHAT_INTEGRATIONS_TH.md)
- [docs/OFFLINE_CHAT_TH.md](C:/Users/gtsgr/SOSAppPro/docs/OFFLINE_CHAT_TH.md)
- [docs/PROJECT_PLAN_TH.md](C:/Users/gtsgr/SOSAppPro/docs/PROJECT_PLAN_TH.md)
- [docs/SETTINGS_TH.md](C:/Users/gtsgr/SOSAppPro/docs/SETTINGS_TH.md)
- [firebase.json](C:/Users/gtsgr/SOSAppPro/firebase.json)
- [firestore.rules](C:/Users/gtsgr/SOSAppPro/firestore.rules)
- [output/verification/auth-050/RESULTS.md](C:/Users/gtsgr/SOSAppPro/output/verification/auth-050/RESULTS.md)
- [output/verification/settings-060/05-profile.png](C:/Users/gtsgr/SOSAppPro/output/verification/settings-060/05-profile.png)
- [output/verification/settings-060/08-closed-sos.png](C:/Users/gtsgr/SOSAppPro/output/verification/settings-060/08-closed-sos.png)
- [output/verification/settings-060/RESULTS.md](C:/Users/gtsgr/SOSAppPro/output/verification/settings-060/RESULTS.md)
- [output/verification/settings-060/settings-network.png](C:/Users/gtsgr/SOSAppPro/output/verification/settings-060/settings-network.png)
- [storage.rules](C:/Users/gtsgr/SOSAppPro/storage.rules)
