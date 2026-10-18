# ผลตรวจการลบบัญชี — 18 ตุลาคม 2026

- รุ่น Cloud 0.10.6 (versionCode 19) build สำเร็จ: `output/apk/SOSAppPro-0.10.6-account-deletion-cloud-debug.apk`
- Android instrumentation: **9 tests ผ่าน** (`AccountDeletionTest`, `AccountDeletionUiTest`, `AuthSwitchTest`, `AuthSwitchUiTest`, `AccountWorkspaceTest`)
- JVM unit tests: **17 tests ผ่าน**
- Node backend tests: **6 tests ผ่าน** รวม integration กับ Firestore/Storage Emulators และทดสอบ retry หลังลบข้อมูลสำเร็จบางส่วน
- ภาพหน้าต่างยืนยันตรวจแล้ว: `delete-account-confirmation.png`
- Firebase deploy สำเร็จ เฉพาะ `deleteAccountData` ใน `sosapp-8a3ef`, `asia-southeast1`, สถานะ **ACTIVE** ตรวจจาก `functions:list`; ฟังก์ชัน Push เดิมยัง ACTIVE
- `git diff --check` ผ่าน

ทดสอบทั้งอีเมลและ Google provider ด้วยบัญชีจำลองใน Auth Emulator: ลบ Auth จริงแล้วสมัครด้วย identity เดิมได้ UID ใหม่ ประวัติของบัญชีเดิมถูกล้าง และการยืนยันด้วยบัญชีอื่น/รหัสผ่านผิดไม่ลบข้อมูล

ขอบเขต: ยังไม่ได้ทดสอบหน้าต่าง Google Credential Manager จริงบนโทรศัพท์ และยังไม่ได้ติดตั้ง APK รุ่นนี้บนโทรศัพท์จริง ฟังก์ชัน production ตรวจการ deploy/สถานะเท่านั้น ไม่ได้ลบบัญชีจริงเพื่อทดสอบ ข้อความและไฟล์ที่ผู้รับได้รับแล้วอาจยังอยู่ตามข้อความอธิบายในหน้าต่างยืนยัน

หลักฐาน: `account-deletion-android-tests.log`, `account-deletion-build.log`, `account-deletion-release-build.log`, `account-deletion-deploy.log`, `account-deletion-functions.json`
