# ผลเตรียม Firebase จริง — 7 ตุลาคม 2026 (Asia/Bangkok)

## ตั้งค่าจริงสำเร็จ

- Project: `sosapp-8a3ef`
- Android app: `1:452977707582:android:d9bd935cda78d5c4629f6f`
- applicationId: `th.ac.rmutt.sosapppro` ตามที่ผู้ใช้เลือกใช้แอป Firebase เดิม
- Kotlin namespace: `com.sosapppro` คงเดิม
- ลงทะเบียน SHA-1 และ SHA-256 ของ debug certificate เครื่องนี้ และตรวจจาก CLI ว่ามีครบทั้งสองค่า
- เปิด Google Sign-In ผ่าน Firebase CLI deploy auth สำเร็จ; SDK config มี OAuth client ทั้งชนิด Android (1) และ Web (3)
- ดึง `app/google-services.json` และแปลงเป็น `cloud.properties` จริง ทั้งสองไฟล์ถูก gitignore
- Firestore `(default)`: STANDARD / FIRESTORE_NATIVE / asia-southeast1 / `freeTier: true` ตรวจด้วย `firestore:databases:get`
- Deploy `firestore.rules` และ `firestore.indexes.json` สำเร็จ
- ติดตั้ง Cloud debug APK บนโทรศัพท์จริงรุ่น V2050 ผ่าน ADB สำเร็จ และตรวจพบ package `th.ac.rmutt.sosapppro`

## การตรวจ

| รายการ | ผล |
|---|---|
| Import config tests (project/package/OAuth/format) | 6/6 ผ่าน |
| Firestore Rules Emulator tests | 6/6 ผ่าน |
| Cloud JVM protocol tests | 5/5 ผ่าน |
| assembleCloudDebug / assembleOfflineDebug / assembleEmulatorDebug | ผ่าน |
| lintCloudDebug | ผ่าน |
| PowerShell setup script syntax | ผ่าน |
| Setup script กับโปรเจกต์จริง | ผ่าน |
| SDK read จาก Firestore จริงโดยไม่ล็อกอิน | ได้ `permission-denied` ตามที่คาด; ไม่ได้เขียนข้อมูล |
| APK metadata | applicationId `th.ac.rmutt.sosapppro`, variant `cloudDebug` |

Build log: `firebase-cloud-build.log` ในโฟลเดอร์เดียวกัน

## ยังไม่ยืนยัน

ยังไม่ได้ลงชื่อเข้าใช้ Google ใน Android app หรือเขียนโปรไฟล์/SOS ด้วย UID จริง จึงยังไม่กล่าวว่าผ่าน end-to-end cloud sync ให้ติดตั้ง `output/apk/SOSAppPro-cloud-debug.apk` แล้วทำตาม `docs/FIREBASE_SETUP_TH.md`

APK นี้เป็น debug build และการเปลี่ยน applicationId ทำให้ Android มองเป็นแอปใหม่เมื่อเทียบกับ package `com.sosapppro` เดิม ข้อมูลในแอปเก่าไม่ได้ย้ายมาอัตโนมัติ
