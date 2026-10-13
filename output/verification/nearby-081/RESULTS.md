# ผลตรวจ SOSAppPro 0.8.1

วันที่ 13 ตุลาคม 2026 (Asia/Bangkok) — vivo V2050, Android 13

## ผลยืนยันสุดท้าย

| การตรวจ | ผล | หลักฐาน |
| --- | --- | --- |
| Android instrumentation ที่เกี่ยวข้อง | 16 ผ่าน, 0 ล้มเหลว/ข้าม | `verified.log`, `android-tests.xml` |
| ปิดสิทธิ์ POST_NOTIFICATIONS จริงก่อนเริ่มทดสอบ | 1 ผ่าน; SOS บันทึกได้และส่ง ACK ซ้ำได้ผ่านผลรับที่เป็น true | `permission-denied.log` |
| JVM unit tests | 9 ผ่าน, 0 ล้มเหลว | `TEST-com.sosapppro.domain.*.xml` |
| Cloud debug build | สำเร็จ | `verified.log` |
| Cloud lint | 0 errors, 35 warnings | `lint-cloud.txt`, `permission-build.log` |
| ติดตั้งอัปเดตแอปหลักและเปิด | สำเร็จ รุ่น 0.8.1 / versionCode 11 | `install.log`, `launch.log`, `installed-version.txt` |

## ขอบเขตที่ทดสอบ

- Fake ConnectionsClient เรียก discovery / connection lifecycle จริงของ NearbyRelay: ยอมรับอัตโนมัติ, ไม่รับ payload ก่อนเชื่อมสำเร็จ, รับ SOS แล้วเก็บ Room และตอบ ACK, ปฏิเสธคำขอเมื่อปิดเครือข่าย
- การขอเชื่อมต่อ/accept ล้มเหลวและการ disconnect ลองใหม่เองโดยไม่ปิดเปิดสวิตช์
- NotificationManager จริงบนโทรศัพท์: หมวดความสำคัญสูง, callback หลัง Room commit, packet ซ้ำพร้อมกันจากหลายงานไม่สร้างแจ้งเตือนซ้ำ, เปิดฐานข้อมูลใหม่แล้วไม่เตือนซ้ำ, พิกัดเปลี่ยนไม่เตือน, ข้อความเปลี่ยนเตือน, ปิดคำขอแล้วลบแจ้งเตือน
- ปฏิเสธข้อมูลเสียหาย/หมดอายุ/revision เก่า; SOS ของตัวเองไม่สร้างการแจ้งเตือนรับเข้า
- แยกการแจ้งเตือนตามบัญชีและล้างเฉพาะบัญชีเดิม
- PendingIntent ของการแจ้งเตือนเปิดหน้าภาพรวมและเลื่อนให้เห็นคำขอ, UI คืนสถานะหลังสร้าง Activity ใหม่, การแจ้งเตือนของอีกบัญชีไม่เปลี่ยนหน้าบัญชีปัจจุบัน
- ชุดเดิม OfflineFlowTest, DirectChatTest, SettingsUiTest และ TabNavigationUiTest ผ่าน

กรณีปฏิเสธสิทธิ์ใช้แอปทดสอบ `.emulator` เท่านั้น: ถอน `android.permission.POST_NOTIFICATIONS` ก่อนเริ่ม instrumentation แล้วรัน `SosNotificationPermissionTest` ด้วย argument `sosPermissionDenied=true` จากนั้นคืนสิทธิ์ใน finally การทดสอบนี้จะข้ามเมื่อรันชุดทั่วไปโดยไม่ส่ง argument เพื่อไม่เปลี่ยนสิทธิ์ระหว่างที่ instrumentation กำลังทำงาน

ทดสอบด้วยข้อมูลสมมติและแอปทดสอบแยกจากแอปหลัก ไม่ได้สร้างหรือส่ง SOS จริงผ่านวิทยุ หลังตรวจเสร็จนำ package ทดสอบที่ติดตั้งในรอบนี้ออก แอปหลักอัปเดตด้วย `adb install -r` โดยไม่ล้างข้อมูล

## ข้อจำกัดหลักฐาน

มีโทรศัพท์เชื่อมต่อเพียงเครื่องเดียว การทดสอบ ConnectionsClient ใช้ตัวจำลอง จึงยังไม่ยืนยันการค้นหา/เชื่อมต่ออัตโนมัติผ่านวิทยุจริงระหว่างสองเครื่อง ระยะทาง หรือการทำงานเบื้องหลังระยะยาว ส่วน notification ตรวจผ่าน Android จริง; เสียง/แบนเนอร์ยังขึ้นกับการตั้งค่าของระบบ ตรวจต่อสองเครื่องตาม `docs/NEARBY_ALERTS_TH.md`

Logs `device-tests.log` และ `final-verification.log` เป็นรอบวิเคราะห์ก่อนแก้ test harness: ActivityScenario ไม่ติดตาม lifecycle เมื่อ intent เปลี่ยนจากการเปิด notification และการเปลี่ยน app-op อย่างเดียวไม่ถอน runtime permission บนเครื่องนี้ ผลยืนยันสุดท้ายคือ `verified.log` และ `permission-denied.log`

## APK

`output/apk/SOSAppPro-0.8.1-cloud-debug.apk`

SHA-256: `1F8EC5F2D6DC1B6752345D31F24D94EA2AC1304980D68039CACC36D9C6E6D88E`
