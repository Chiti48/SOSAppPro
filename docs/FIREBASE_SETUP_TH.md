# เชื่อม Firebase จริง — SOSAppPro

เป้าหมาย: โปรเจกต์ **SOSApp / `sosapp-8a3ef`**, Android package **`th.ac.rmutt.sosapppro`**, รุ่น **`cloudDebug`**

## สถานะวันที่ 7 ตุลาคม 2026

- แอปมี Firebase Auth ผ่าน Google Credential Manager และ Firestore upload อยู่แล้ว
- ใช้ Android app เดิม `1:452977707582:android:d9bd935cda78d5c4629f6f` และเปลี่ยน applicationId ตามที่ผู้ใช้เลือก; namespace ของ Kotlin ยังเป็น `com.sosapppro`
- เพิ่ม SHA-1/SHA-256 ของ debug keystore และดึง SDK config จริงเป็น `app/google-services.json` กับ `cloud.properties` แล้ว
- เปิด Google Sign-In สำเร็จผ่าน `firebase.cloud.json`; CLI สร้าง Default Web App สำหรับ provision OAuth ให้โดยอัตโนมัติ
- สร้าง Firestore `(default)` แบบ **STANDARD / FIRESTORE_NATIVE / asia-southeast1** ตามที่ผู้ใช้เลือก และ deploy rules/indexes แล้ว; server ยืนยัน `freeTier: true`
- ยังต้องยืนยัน Google Sign-In และซิงก์โปรไฟล์/SOS ด้วยบัญชี Google บนอุปกรณ์จริง
- ผลตรวจ: build Cloud/Offline/Emulator ผ่าน, Cloud lint ผ่าน, config tests 6 + rules tests 6 + Cloud unit tests 5 ผ่านทั้งหมด และ Firestore server จริงปฏิเสธ unauthenticated read ตาม rules โดยไม่ได้เขียนข้อมูลทดสอบขึ้น Cloud
- `.firebaserc` มี alias `cloud` ไป `sosapp-8a3ef`; default ยังเป็น `demo-sosapppro` สำหรับทดสอบเดิม ทุกคำสั่ง Cloud ด้านล่างระบุ project โดยตรง

## 1. ล็อกอิน CLI

จาก PowerShell ที่โฟลเดอร์โปรเจกต์:

```powershell
npx -y firebase-tools@latest login
npx -y firebase-tools@latest apps:list ANDROID --project sosapp-8a3ef
```

เลือกบัญชี Google ที่เปิดโปรเจกต์ SOSApp ได้ การล็อกอินในเว็บ Console ไม่ได้ล็อกอิน CLI โดยอัตโนมัติ

## 2. ลงทะเบียน Android และเปิด Google Sign-In

```powershell
.\scripts\setup-firebase.ps1
```

สคริปต์ค้นหาแอป package `th.ac.rmutt.sosapppro` ก่อน และสร้างเฉพาะเมื่อยังไม่มี จากนั้นเพิ่ม SHA-1/SHA-256 ของ debug keystore เครื่องนี้เฉพาะค่าที่ยังไม่มี และดึง `app/google-services.json` ผ่าน Firebase CLI

Google provider เปิดแล้วในรอบนี้ หากต้องตั้งค่าใหม่ ใช้คำสั่งด้านล่าง โดยตรวจ support email ใน `firebase.cloud.json` ให้เป็นของเจ้าของโปรเจกต์ก่อน แล้วรัน setup ซ้ำ สคริปต์จะสร้าง `cloud.properties` จาก config ที่ดาวน์โหลดมา โดยเลือก OAuth `client_type=3` (Web client) สำหรับ Google Sign-In

```powershell
npx -y firebase-tools@latest deploy --only auth --config firebase.cloud.json --project sosapp-8a3ef
.\scripts\setup-firebase.ps1
```

ตรวจสถานะ provider ได้ที่ [Authentication → Sign-in method](https://console.firebase.google.com/project/sosapp-8a3ef/authentication/providers)

ค่า debug certificate ของเครื่องนี้ ตรวจด้วย `.\gradlew.ps1 :app:signingReport`:

```text
SHA-1:   3B:39:6B:FA:A5:EB:97:C6:5C:48:0D:7E:58:5B:E4:11:20:ED:92:1E
SHA-256: 96:90:56:54:86:48:51:7E:95:67:76:A7:BB:0D:72:74:BE:7E:45:57:E8:F2:20:CB:5F:C9:B6:CC:9B:E9:37:ED
```

หากเปลี่ยนเครื่อง/keystore ให้รันสคริปต์ซ้ำ ส่วน release/Play Store ต้องเพิ่ม certificate ของการเซ็นรุ่นนั้นต่างหาก

แอปเริ่ม Firebase ผ่าน `FirebaseOptions` ของ named app `sos-cloud` อยู่แล้ว จึงใช้ `cloud.properties` เป็น input ของ BuildConfig โดยไม่ต้องเพิ่ม Google Services Gradle plugin อีกชุด ห้ามใส่ service account/private key ลงในแอป ไฟล์ config และสำรอง `cloud.properties.bak` ถูก gitignore แล้ว

หากมี SDK config อยู่แล้ว ใช้คำสั่ง import แยกได้:

```powershell
node scripts/import-firebase-config.mjs app/google-services.json
```

ตัว import ตรวจ project, package, app ID, project number และ Web OAuth ก่อนเขียนไฟล์ หากไม่ผ่านจะคง `cloud.properties` เดิมไว้ หากผ่านจะสำรองไฟล์เดิมเป็น `.bak` ก่อนแทนที่

## 3. ตรวจ Firestore และติดตั้ง rules

```powershell
npx -y firebase-tools@latest firestore:databases:list --project sosapp-8a3ef
npx -y firebase-tools@latest firestore:databases:get '(default)' --project sosapp-8a3ef
```

โค้ดปัจจุบันใช้ฐานข้อมูล `(default)` และ document API การตั้งค่า Cloud อยู่ใน `firebase.cloud.json` แยกจาก `firebase.json` ที่ใช้กับ Emulator สคริปต์ setup ดึง config อย่างเดียว ส่วนคำสั่ง deploy ด้านล่างสามารถสร้างฐานข้อมูลที่กำหนดไว้ได้เมื่อยังไม่มี

เมื่อยืนยันฐานข้อมูลและตรวจ rules เดิมในโปรเจกต์แล้ว ให้ติดตั้ง `firestore.rules` และ `firestore.indexes.json` ของแอปนี้ คำสั่งนี้มีผลต่อ rules ของฐานข้อมูลจริง:

```powershell
npx -y firebase-tools@latest deploy --only firestore --config firebase.cloud.json --project sosapp-8a3ef
```

Rules ใน repo อนุญาตเฉพาะเจ้าของ UID อ่าน/เขียนโปรไฟล์อุปกรณ์และข้อความของตนเอง พร้อมตรวจ schema/revision ไม่ใช้ test mode ที่เปิดข้อมูลสาธารณะ

## 4. Build และตรวจการเชื่อมจริง

```powershell
.\gradlew.ps1 :app:validateCloudConfig :app:assembleCloudDebug
.\gradlew.ps1 :app:installCloudDebug
```

บนเครื่องนี้ APK จะอยู่ `%LOCALAPPDATA%\SOSAppPro\build\app\outputs\apk\cloud\debug\app-cloud-debug.apk` การ build รุ่น Cloud จะหยุดพร้อมคำแนะนำถ้าค่า config ไม่ครบ ส่วน offline/emulator ยัง build ได้ตามเดิม

สำเนา APK ที่พร้อมส่งไปติดตั้ง: `output/apk/SOSAppPro-cloud-debug.apk` ผลตรวจบันทึกใน `output/verification/FIREBASE_CONNECTION_TH.md`

1. ใช้อุปกรณ์ที่มี Google Play services และบัญชี Google → โปรไฟล์ → ผูกบัญชี Google
2. ตรวจผู้ใช้ใหม่ใน Firebase Authentication
3. ตั้งชื่อโปรไฟล์ทดสอบและบันทึก → คิวต้องขึ้น Synced
4. สร้าง SOS ที่ระบุชัดว่าเป็นข้อมูลทดสอบ แล้วตรวจใน Firestore:
   `users/{Firebase UID}/devices/{Local UUID}` และ collection `messages` ใต้ device นั้น
5. ปิดอินเทอร์เน็ต แก้ข้อมูล แล้วเปิดอินเทอร์เน็ตใหม่ → ตรวจว่าคิวส่งสำเร็จและ revision บน server ตรงกัน

การ build ผ่านไม่ได้ยืนยันว่าล็อกอินหรือซิงก์ Cloud สำเร็จ ต้องตรวจขั้นตอนข้างต้นด้วยบัญชีและอุปกรณ์จริง รุ่น Cloud กับ Offline ใช้ package เดียวกันจึงติดตั้งแทนกันและใช้ข้อมูลเดิมได้ รุ่น Emulator ใช้ package `.emulator` แยกต่างหาก

เนื่องจากรอบนี้เปลี่ยน applicationId จาก `com.sosapppro` เป็น `th.ac.rmutt.sosapppro` Android จะมองว่าเป็นแอปใหม่เมื่อเทียบกับ APK เดิม ข้อมูล Room ในแอป package เก่าจะไม่ย้ายตามมาอัตโนมัติ

## ตรวจในเครื่อง

```powershell
node --test tests/firebase-config.test.mjs
# เมื่อ Firestore Emulator เปิดอยู่
$env:FIRESTORE_EMULATOR_HOST = '127.0.0.1:8080'
npm run test:rules
```

อ้างอิง: [Firebase Android setup](https://firebase.google.com/docs/android/setup), [Google Sign-In บน Android](https://firebase.google.com/docs/auth/android/google-signin)
