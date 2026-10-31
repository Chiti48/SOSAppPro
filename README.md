# SOSAppPro — Android offline-first prototype

รุ่น **0.10.11** แสดงวิดีโอเป็นภาพปกจากคลิปจริงพร้อมปุ่มเล่น ทั้งแชต Nearby, Cloud และก่อนส่ง ซ่อนชื่อไฟล์ ขนาด และข้อความสถานะยาวใต้วิดีโอ แตะภาพปกเพื่อดูในแอปได้ โดยภาพปกของวิดีโอที่รับมาจะแสดงเมื่อมีไฟล์ครบในเครื่อง

รุ่น **0.10.10** บีบอัดวิดีโอที่แนบใหม่ก่อนส่งทั้ง Nearby และ Cloud: MP4/H.264 สูงสุดด้านยาว 640 และด้านสั้น 360 พิกเซล (ปรับลงให้เข้ากับตัวเข้ารหัส), เป้าหมาย 15 fps, วิดีโอ 300 kbps และเสียง AAC 32 kbps เก็บความยาวและเสียงเดิมโดยไม่แก้ต้นฉบับ รับไฟล์ต้นฉบับได้ถึง 256 MB แต่หลังเตรียมต้องไม่เกิน 10 MB; คลิปไม่เกิน 128 KB ไม่เข้ารหัสใหม่ และเลือกเก็บไฟล์ที่เล็กกว่า แตะ “ดูวิดีโอในแอป” เพื่อเล่น หยุด และเลื่อนคลิปได้ในห้อง Nearby/Cloud ไฟล์ Nearby ต้องรับครบก่อนเปิด ส่วน Cloud ดาวน์โหลดครั้งแรกแล้วเล่นจากสำเนาในเครื่อง ความเร็วส่งจริงยังขึ้นกับสัญญาณและเครื่องคู่สนทนา

รุ่น **0.10.9** ใช้แอพเดียวรองรับออนไลน์และออฟไลน์: บันทึกในเครื่องและส่งผ่าน Nearby ได้โดยไม่ต้องมีอินเทอร์เน็ต; เข้าสู่ระบบเพื่อใช้แชต Cloud, Push และซิงก์เมื่อมีอินเทอร์เน็ต ชื่อ `cloud` เป็นชื่อ build ภายในเท่านั้น ไม่มี APK Offline แยกอีกต่อไป ติดตั้ง/อัปเดตโทรศัพท์ด้วย `scripts/update-phone.ps1` โดยไม่ล้างข้อมูลเดิม

รุ่น **0.10.8** เปลี่ยนธีมจากสีน้ำเงินเป็นชมพู `#FFC0CB` พร้อมตัวอักษรและไอคอนชมพูเข้มเพื่อให้อ่านชัด

รุ่น **0.10.7** ปรับ UI ให้โปร่งขึ้น: หัวข้อหลักชุดเดียว คำอธิบายเพิ่มเติมผ่าน ⓘ การ์ดประเภทพื้นโทนเดียว และรายการแชต/SOS แบบแถวคั่นเส้นบาง ดู [รายละเอียด UI](docs/UI_REFINEMENT_TH.md)

รุ่น **0.10.6** เพิ่มปุ่ม **ลบบัญชีถาวร** ยืนยันด้วยบัญชีเดิม ลบบัญชีและประวัติบนเครื่อง พร้อมล้างข้อมูลสำรองส่วนตัวบน Cloud สมัครด้วย Google/อีเมลเดิมใหม่ได้ ดู [คู่มือการลบบัญชี](docs/ACCOUNT_DELETION_TH.md)

รุ่น **0.10.0** เพิ่ม **ศูนย์กู้ภัย** หน้าจอเฉพาะสำหรับผู้ช่วย: เปิดสถานะพร้อมช่วยเหลือ ดูภาพรวม ค้นหา/กรองเหตุ เรียงระยะจากพิกัด เปิดแชตและแผนที่ รับเคส–กำลังช่วย–เสร็จสิ้น พร้อมบันทึกภารกิจส่วนตัวที่เก็บแยกตามบัญชีบนเครื่อง ดู [คู่มือศูนย์กู้ภัย](docs/RESCUE_0100_TH.md)

รุ่น **0.9.0** เพิ่มรายชื่อผู้ช่วยเหลือพร้อมเวลาอัปเดต กด SOS แล้วบันทึกพร้อมเริ่มเครือข่ายและค้นหาพิกัด แชต/ไฟล์ Nearby ส่งต่อผ่านตัวกลางแบบเข้ารหัส และสำรองประวัติของแต่ละบัญชีไป Cloud หลังได้รับการยืนยันจากเซิร์ฟเวอร์ ดู [คู่มือรุ่น 0.9.0 และรายการตรวจรับ](docs/OFFGRID_090_TH.md) ยังต้องตรวจวิทยุจริง 2–3 เครื่องก่อนสรุปความพร้อมภาคสนาม

รุ่น **0.8.1** เชื่อมต่อ Nearby อัตโนมัติเมื่อทั้งสองเครื่องเปิดเครือข่ายใกล้ตัว ไม่ต้องยืนยันรหัสอีก พร้อมลองเชื่อมใหม่และแจ้งเตือน SOS ที่รับเข้า แตะเพื่อเปิดคำขอ ไม่เตือนซ้ำจากข้อมูล revision เดิม ดู [คู่มือเครือข่ายอัตโนมัติและแจ้งเตือน SOS](docs/NEARBY_ALERTS_TH.md)

รุ่น **0.8.0** เพิ่มการ์ดตำแหน่งและแผนที่ใน SOS/แชต แชร์พิกัดสดต่อเนื่องพร้อมบริการเบื้องหลังและปุ่มหยุดใน notification แสดงเส้นทางเดิน/รถยนต์ออนไลน์ ดู [คู่มือตำแหน่งและการนำทาง](docs/LIVE_LOCATION_TH.md) สำหรับวิธีใช้งานและข้อจำกัดออฟไลน์

รุ่น **0.7.1** ปัดซ้าย/ขวาเพื่อสลับห้าแท็บหลัก เพิ่มแอนิเมชันเลื่อน เฟด และย่อ–ขยายเมื่อเปลี่ยนหน้า พร้อมซ่อนแถบนำทางขณะอยู่ในห้องสนทนา ดู [การนำทางและแอนิเมชัน](docs/TAB_NAVIGATION_TH.md)

รุ่น **0.7.0** รวมรายการแชต Cloud และ Nearby ในหน้าเดียว คงช่องทางของแต่ละห้อง แก้การวางข้อความเชิญและเปิดห้องทันที เพิ่มกล้อง เสียง รูป/วิดีโอ สติกเกอร์พื้นฐาน เอกสาร ตำแหน่ง และผู้ติดต่อ รวมถึงส่งไฟล์ผ่าน Nearby แบบรับต่อได้ ดู [คู่มือแชตรุ่น 0.7.0](docs/CHAT_070_TH.md)

รุ่น **0.6.0** เพิ่มหน้าตั้งค่า ตรวจการเชื่อมต่อ/สิทธิ์ ตั้งค่าตัวกรอง SOS และคู่มือออฟไลน์ เปลี่ยน SOS ที่ปิดแล้วเป็นกากบาท และแสดงสถานะโปรไฟล์ที่บันทึกแล้ว ดู [คู่มือการตั้งค่า](docs/SETTINGS_TH.md)

รุ่น **0.5.0** แยกโปรไฟล์ SOS และแชตตามบัญชี รองรับออกจากบัญชีแล้วเข้าสู่บัญชีอื่นบนเครื่องเดิม โดยต้องปิด SOS ก่อนเปลี่ยนบัญชี และเก็บประวัติเดิมไว้ ดู [คู่มือเปลี่ยนบัญชี](docs/AUTH_ACCOUNTS_TH.md)

รุ่น **0.4.0** เพิ่มแชตข้อความออฟไลน์ผ่าน Nearby: แตะการ์ด SOS ที่ได้รับเพื่อเปิดห้องกับอุปกรณ์ต้นทาง ไม่ต้องลงชื่อเข้าใช้หรือแลกรหัสเชิญ มีคิวถาวรและ ACK จากผู้รับ รองรับการเชื่อมต่อโดยตรงและต้องอัปเดตทั้งสองเครื่อง ดู [คู่มือแชตออฟไลน์](docs/OFFLINE_CHAT_TH.md)

แอป Android Kotlin + Jetpack Compose สำหรับบันทึกและส่งต่อ SOS โดยใช้ Room เป็นแหล่งข้อมูลหลัก ตั้งค่าโปรเจกต์จริง **SOSApp (`sosapp-8a3ef`)** พร้อม Google Sign-In และ Firestore Standard ที่สิงคโปร์แล้ว; ขั้นตอนทดสอบด้วยบัญชี Google อยู่ใน [คู่มือเชื่อม Firebase จริง](docs/FIREBASE_SETUP_TH.md)

## สิ่งที่ทำงานในรอบนี้

1. **โปรไฟล์ + Auth:** เปิดครั้งแรกสร้าง Local UUID และกุญแจอุปกรณ์ใน Android Keystore; อ่าน/แก้ไข/ลบชื่อและสถานะ/กู้โปรไฟล์ใน Room; ผูก Firebase UID โดย Local UUID ไม่เปลี่ยน; สมัคร/เข้าสู่ระบบ Email สำหรับ Emulator; โค้ด Google Sign-In แยกใน cloud flavor
2. **SOS CRUD:** สร้าง อ่าน แก้ไข ปิดคำขอ และซ่อนประวัติแบบ tombstone; GPS ไม่ต้องใช้อินเทอร์เน็ต; บันทึกได้เมื่อไม่มีพิกัด; Nearby Connections ส่งต่อข้อความ SOS ที่ลงลายเซ็นและรับ ACK หลังปลายทาง commit Room
3. **คิวซิงก์:** Outbox ใน transaction เดียวกับข้อมูล; WorkManager ส่งโปรไฟล์และ SOS ของตนเองไป Firestore; แสดง Pending / Sent / Synced ตามหลักฐาน; retry เมื่อเครือข่ายล้มเหลวและแยกข้อผิดพลาดที่ต้องแก้ไข

UI รุ่น 0.3.0 มี 5 แท็บ: ภาพรวม, SOS, คิวข้อมูล, โปรไฟล์ และแชต ใช้พื้นหลังอ่อน การ์ดขาว ฟอนต์ Noto Sans Thai สีกรมท่า ปุ่มหลักสีเขียวอมฟ้า และ SOS สีแดง พร้อมข้อความสถานะไม่ใช้สีอย่างเดียว ดู [รายละเอียด UX/UI รุ่น 0.2.0](docs/UX_UI_REDESIGN_TH.md)

**Chat Integrations:** แชต Cloud 1:1 ผ่านรหัสเชิญและแชต Nearby อยู่ในรายการเดียว มี badge ข้อความยังไม่อ่าน ค้นหาข้อมูลที่โหลดลงเครื่องแล้ว และแนบไฟล์สูงสุด 10 MB ทั้งสองช่องทาง รุ่น 0.9.0 ส่ง Nearby ผ่านตัวกลางได้เมื่อทุกเครื่องรองรับรุ่นนี้ และรอ ACK หลังผู้รับบันทึกครบ ประวัติ Nearby สำรองในบัญชีเจ้าของ ส่วนการส่งถึงคู่สนทนายังผ่าน Nearby ห้อง Cloud ใช้ Firebase ตามเดิม พร้อมแจ้งเตือนข้อความใหม่ทั้ง Cloud/Nearby และ SOS ที่อัปเดต รวมพิกัด รุ่น 0.10.1 เพิ่ม FCM + Cloud Functions สำหรับ Push ขณะไม่ได้เปิดแอป ดู [รายละเอียดและข้อจำกัดการแจ้งเตือน](docs/NOTIFICATIONS_TH.md) และ [การตั้งค่า Push](docs/PUSH_TH.md)

## เริ่มใช้งานบนเครื่องนี้ (PowerShell)

Repository เก็บ source code, เอกสาร และผลทดสอบ ส่วน APK, `local.properties`, `cloud.properties`, `app/google-services.json` และ signing keys ไม่อยู่ใน Git หลัง clone ให้ตั้งค่า Android SDK ของเครื่องและใช้ [คู่มือ Firebase](docs/FIREBASE_SETUP_TH.md) เพื่อดึง config และสร้าง APK ใหม่

ต้องมี JDK 21, Android SDK 36, Node.js 22 หรือ 24 และอุปกรณ์ Android 8 ขึ้นไปที่มี Google Play services

```powershell
npm ci
# Terminal 1 — เปิด Auth 9099, Firestore 8080, Emulator UI 4000
.\scripts\start-emulators.ps1

# Terminal 2 — เปิด Android Emulator ก่อน
.\gradlew.ps1 :app:assembleEmulatorDebug :app:installEmulatorDebug
```

ไฟล์ `local.properties` ให้ Android Studio สร้าง SDK path ของเครื่องนั้นเอง ตัวอย่าง Windows: `sdk.dir=C\:/Users/NAME/AppData/Local/Android/Sdk`

สคริปต์ PowerShell รองรับพาธโปรเจ็กต์ที่มีภาษาไทย โดยวาง build output ที่ `%LOCALAPPDATA%/SOSAppPro/build/app` และสำเนา Firebase Emulator config ที่ `%LOCALAPPDATA%/SOSAppPro/firebase-emulator` ไม่เปลี่ยน source code ต้นฉบับ หลังแก้ rules ต้องเริ่มสคริปต์ emulator ใหม่

ถ้า checkout อยู่พาธภาษาอังกฤษ สามารถใช้ `gradlew.bat` หรือ `./gradlew` และ `npm run emulators` ได้ตามปกติ

### เลือกรุ่นแอป

| Flavor | การใช้งาน |
|---|---|
| `emulatorDebug` | Auth/Firestore บนคอมพิวเตอร์ผ่าน `10.0.2.2`; อีเมล/รหัสผ่านทดสอบเท่านั้น |
| `cloudDebug` | แอพหลักออนไลน์ + ออฟไลน์: Room + Nearby และ Google Sign-In + Firestore จริง; ใช้ `scripts/setup-firebase.ps1` ตั้งค่า Firebase ก่อน build |

Android Emulator: หน้าโปรไฟล์ → ใส่อีเมลทดสอบและรหัสผ่านอย่างน้อย 6 ตัว → สร้างบัญชี → บันทึกโปรไฟล์/SOS → ดูผลที่ `http://127.0.0.1:4000` ถ้า server ปิดอยู่ ข้อมูลยังอยู่ใน Room

Cleartext อนุญาตเฉพาะ emulator flavor และผูกบริการบน localhost จึงไม่มีบริการ Cloud ที่คิดค่าใช้จ่าย ข้อมูล Emulator เป็นข้อมูลทดสอบและไม่ export อัตโนมัติเมื่อหยุดบริการ

## ทดสอบ

```powershell
# ให้ Firebase Emulator ทำงานอยู่ก่อน; tests ล้างเฉพาะข้อมูล demo project
$env:FIRESTORE_EMULATOR_HOST = '127.0.0.1:8080'
npm run test:rules

# เปิด Android Emulator แล้วรัน; Cloud test ใช้บัญชีจำลองใน demo project
.\gradlew.ps1 :app:testEmulatorDebugUnitTest :app:connectedEmulatorDebugAndroidTest :app:lintEmulatorDebug
```

`tests/firestore.rules.test.mjs` ตรวจ owner access, schema/size, injection, immutable identity, revision และ tombstone; `OfflineFlowTest` ตรวจ Room reopen, revision race และส่งต่อจำลอง 3 nodes; `EmulatorCloudTest` ตรวจ Auth → Room → Worker → Firestore server; `UiFlowTest` กรอกฟอร์มจริงและตรวจ Room/outbox

ดูผลการตรวจจริงและขั้นตอนทดสอบโทรศัพท์ใน [docs/TESTING_TH.md](docs/TESTING_TH.md) และ schema/ข้อแก้ไขจากข้อเสนอใน [docs/IMPLEMENTATION_TH.md](docs/IMPLEMENTATION_TH.md)

การปรับความเสถียร A → B → C สำหรับ MiniProject, อายุของกุญแจ, สถานะการรับฝากไฟล์ และขั้นตอนทดสอบสามเครื่อง อยู่ใน [docs/ABC_RELIABILITY_TH.md](docs/ABC_RELIABILITY_TH.md)

การปรับความเร็วส่งรูปและถ่ายรูปในแชตใกล้ตัว พร้อมผลวัดจำนวนรอบรับ–ส่ง อยู่ใน [docs/PHOTO_SPEED_TH.md](docs/PHOTO_SPEED_TH.md)

ดูชื่อเครื่อง แบตเตอรี่ และแยกการเชื่อมตรงกับข้อมูลผ่านตัวกลางตาม [คู่มือทดสอบเครือข่ายสามเครื่อง](docs/NETWORK_VISIBILITY_TH.md)

## โครงสร้าง

```text
app/src/main/java/com/sosapppro/
  MainActivity.kt           Compose screens, permissions, UI actions
  SOSApplication.kt         dependency graph
  data/                     Room, repository, device keys, GPS
  domain/                   signed SOS protocol, validation, merge policy
  relay/                    Nearby transport + foreground service
  cloud/                    Firebase Auth, Firestore, WorkManager
app/src/test/               protocol tests (JVM)
app/src/androidTest/        Room, UI, Firebase integration tests
app/schemas/               exported Room schemas 1, 2, 3, 4
firestore.rules            owner-scoped document rules
tests/                     Firestore Rules Emulator tests
scripts/                   Windows Emulator launcher
docs/                      design, implementation, test matrix
output/                    existing presentation + APK/screenshots from this implementation
```

## ขอบเขตที่ยังไม่เสร็จ

- ยังไม่ทดสอบวิทยุ P2P บนโทรศัพท์จริงอย่างน้อย 2 เครื่อง; การจำลอง 3 nodes ไม่ใช่หลักฐาน multi-hop ผ่านวิทยุ ต้องใช้ 3 เครื่องและแยก A–C ออกจากกันเพื่อยืนยัน
- แชต/ไฟล์หลายทอดและประกาศผู้ช่วยเหลือเพิ่มใน 0.9.0 พร้อมผลจำลอง แต่ยังต้องตรวจวิทยุจริง แผนที่ออฟไลน์ยังไม่รองรับ; สถานะผู้ช่วยเหลือเป็นการประกาศตนเอง
- สำรอง Cloud เฉพาะโปรไฟล์/SOS ของอุปกรณ์และสำเนาแชต Nearby ของเจ้าของบัญชี; SOS ที่รับมาเก็บและส่งต่อ P2P แต่ไม่ส่งขึ้น Cloud ในนามต้นทาง ยังไม่มี public rescue inbox/gateway upload หรือ cloud restore ข้ามเครื่อง
- ตั้งค่า Google OAuth และ Firebase จริงแล้ว แต่ยังต้องยืนยันการลงชื่อเข้าใช้และซิงก์ด้วยบัญชี Google บนอุปกรณ์; ยังไม่มี Phone Auth
- ปุ่ม “ลบบัญชีถาวร” ลบ Firebase Auth และข้อมูลบัญชีบนเครื่อง พร้อมล้างข้อมูลสำรองส่วนตัวบน Cloud ตามหลัง สมัครด้วย Google/อีเมลเดิมใหม่ได้; “ลบโปรไฟล์” และ “ซ่อนประวัติ” ยังเป็น soft delete ส่วนข้อความที่ส่งให้ผู้อื่นแล้วอาจยังอยู่กับผู้รับ ดู [การลบบัญชี](docs/ACCOUNT_DELETION_TH.md)
- SOS เป็นประกาศที่ relay อ่านและส่งต่อได้ ส่วนซองแชตหลายทอดรุ่น 0.9.0 เข้ารหัสถึงผู้รับ; ไม่มี forward secrecy หรือการตรวจคริปโตจากภายนอก และลายเซ็นไม่ยืนยันว่าผู้ส่งเป็นเจ้าหน้าที่
- Nearby ไม่ได้สร้าง multi-hop ให้อัตโนมัติ; แอปเป็นผู้จัดการ relay, TTL และ duplicate suppression; ระยะ 50 เมตรเป็นตัวอย่าง ไม่ใช่ระยะรับประกัน

รุ่นนี้เป็นต้นแบบสำหรับพัฒนาและทดสอบ ยังไม่ผ่านการรับรองความพร้อมใช้ในเหตุฉุกเฉินจริง
