# แยกหน้าโปรไฟล์ — 20 ตุลาคม 2026

แท็บโปรไฟล์เป็นหน้าสรุปชื่อ/สถานะและเมนูเข้า 3 หน้าย่อย: แก้ไขโปรไฟล์, บัญชี Cloud, ข้อมูลอุปกรณ์ แต่ละหน้ามีปุ่มย้อนกลับและซ่อนแถบแท็บล่าง เปิดการตั้งค่าแล้วกลับมาหน้าเดิมได้ แบบร่างชื่อ/สถานะยังอยู่เมื่อย้อนกลับหรือคืนสถานะหน้าจอ

การออกจากบัญชี/ลบบัญชีนำกลับหน้าบัญชีโดยตรง ปุ่มผูกบัญชีจากคิวซิงก์เปิดหน้านี้เช่นกัน การแจ้งเตือนยังเปิดหน้า SOS/แชตได้จากหน้าย่อย การยืนยันก่อนลบและข้อจำกัดเมื่อมี SOS เปิดอยู่คงเดิม

ผลตรวจ:

- `assembleOfflineDebug`, `assembleOfflineDebugAndroidTest`, `assembleCloudDebug`, `testOfflineDebugUnitTest`, `lintOfflineDebug` สำเร็จ — `build.log`
- Unit tests 17 รายการผ่าน — `TEST-*.xml`
- UI tests 8 รายการผ่านรวมสองรอบ: `ProfileNavigationUiTest` 2, `TabNavigationUiTest` 1, `SettingsUiTest` 1, `SosLayoutTest` 3 ใน `ui-tests.log`; `UiFlowTest` 1 ใน `profile-save-test.log`
- รอบแรก `UiFlowTest` ถูกหน้าขอสิทธิ์ Android ขวางหลังส่ง SOS จึงให้สิทธิ์เฉพาะแอปบน Emulator แล้วรันทดสอบนี้ใหม่ ผ่านการบันทึกโปรไฟล์ลง Room และเปิด/ปิด SOS
- Lint: 0 errors, 46 warnings — `lint.xml`
- ตรวจภาพหน้าจอจริงทั้งสี่หน้าแล้ว ภาพใช้ข้อมูลจำลองและ offline flavor; APK ที่ส่งให้เป็น cloudDebug
- การล็อกอิน/ลบบัญชีกับ Firebase จริงไม่ได้ทำในรอบนี้ ส่วน UI ยืนยัน/ยกเลิกการลบและเส้นทางเข้าหน้าบัญชีตรวจด้วย callback จำลอง

ภาพ: `profile-overview.png`, `profile-edit.png`, `profile-account.png`, `profile-device.png`

APK: `../../apk/SOSAppPro-0.10.8-profile-pages-debug.apk` (versionName 0.10.8, versionCode 21) รวมการแก้ส่งรูปออฟไลน์จากรอบก่อน

SHA-256: `9bc6d62c27dd0728c5926ab5ce7943f7089b5c65d3089ef126ea48d0d55745da`
