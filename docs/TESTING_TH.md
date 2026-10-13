# แผนและผลทดสอบ

สภาพแวดล้อมรอบทดสอบฐานเดิม: Windows 11, JDK 21, Android SDK 36, Android Emulator `OffGridSOS_API33` (Android 13/API 33), Firebase Auth/Firestore Emulator project `demo-sosapppro`

รอบ UX/UI วันที่ 7 ตุลาคม 2026 ทดสอบบน vivo V2050 จริง (Android 13) ด้วย package แยก `.emulator`: UI 3 tests และ unit 5 tests ผ่าน ดู [ผลตรวจและภาพหน้าจอรุ่น 0.2.0](UX_UI_REDESIGN_TH.md#ผลตรวจรุ่น-020) รอบนี้ไม่ได้ทดสอบวิทยุระหว่างหลายเครื่องหรือ Firebase end-to-end ซ้ำ

## การทดสอบอัตโนมัติ

ผลสุดท้ายบันทึกหลัง build ที่ `output/verification/RESULTS.md` โดยแยก protocol/Room simulation ออกจากการทดสอบวิทยุจริง ไม่อ้างว่า Emulator พิสูจน์ระยะหรือ multi-hop radio ได้

| ชุด | สิ่งที่ตรวจ |
|---|---|
| ProtocolTest | ลงลายเซ็น/แก้ payload, revision ซ้ำหรือย้อน, cancel/delete ไม่ resurrect, GPS/TTL ไม่ถูกต้อง, retention policy |
| OfflineFlowTest | ปิดเปิดฐานข้อมูลแล้วยังมี UUID/SOS/outbox, old ACK race, binding บัญชีเดิม, จำลอง A→B→C, duplicate/cancel, CRUD tombstones |
| EmulatorCloudTest | สมัครบัญชีจำลอง, local UUID คงเดิม, profile/SOS จาก Room ผ่าน Worker ถึง server, update/cancel/delete และ server-confirmed ACK |
| UiFlowTest | กรอกชื่อและ SOS ผ่าน Compose แล้วตรวจ Room และ Pending จริง |
| Firestore rules | 6 ชุด ครอบคลุม owner/unauthenticated/cross-user, privilege injection, bounded schema, immutable identity/revision และ SOS tombstone |

## ทดสอบโทรศัพท์จริงอย่างน้อย 2 เครื่อง — ยังไม่ได้ทำ

1. ติดตั้ง `offlineDebug` APK บน A และ B ที่มี Google Play services; สร้างชื่อโดยปิด mobile data และไม่เชื่อม Wi-Fi router แต่เปิด Wi-Fi radio และ Bluetooth
2. A สร้าง SOS ขณะยังปิด Nearby → ต้องเห็น Pending; force stop แล้วเปิดใหม่ต้องมีข้อมูลเดิม
3. เปิดเครือข่ายใกล้ตัวทั้ง A/B; อนุญาต runtime permissions; รุ่น 0.8.1 ขึ้นไปต้องเชื่อมต่อโดยไม่มีปุ่มยืนยันรหัสทั้งคู่
4. B ต้องเห็นข้อความ/พิกัดตรงกับ A; A เห็น Sent หลัง B commit; บันทึกวิดีโอและ Room/logcat ยืนยันลำดับ
5. ปิด Bluetooth หรือเดินออกระยะระหว่างส่ง → ข้อมูลไม่หาย/ไม่ขึ้น Sent ปลอม; กลับมาเชื่อมใหม่ → รับข้อความครบโดยไม่ซ้ำ
6. แก้ SOS, ยกเลิก และเชื่อมต่ออีกครั้ง → B ต้องได้ revision ใหม่; ทดสอบ replay ข้อความเก่าไม่ทำให้ active กลับมา
7. ปิดสิทธิ์ Nearby/GPS, ไม่มี GPS, storage ใกล้เต็ม, ปิดแอประหว่างส่ง, ล็อกจอและ battery saver; บันทึกรุ่นเครื่อง/Android/Google Play services/พฤติกรรม

ส่ง SMS หรือโทรศัพท์ไม่ได้เป็นส่วนหนึ่งของการทดสอบนี้ แอปไม่มีช่องทางนั้น

## ยืนยัน multi-hop ต้องมี 3 เครื่อง

A เชื่อม B และ B เชื่อม C โดยพิสูจน์ว่า A ไม่ได้เชื่อม C; A สร้าง SOS → B บันทึกแล้วรับ ACK → C รับจาก B; ปิด A หลัง B รับแล้วและให้ B เดินไปพบ C เพื่อยืนยัน store-and-forward; ตรวจ hops ลดและ revision เดิม; ไม่มีการรับประกันระยะ 50 เมตร ต้องวัดในสถานที่จริง

## โทรศัพท์จริง + Firebase Emulator ผ่าน USB

สร้าง `cloud.properties` จากตัวอย่าง กำหนด `emulatorHost=127.0.0.1` แล้ว build `emulatorDebug` ใหม่ ใช้ serial ของเครื่องจริง:

```powershell
adb -s SERIAL reverse tcp:9099 tcp:9099
adb -s SERIAL reverse tcp:8080 tcp:8080
adb -s SERIAL install -r PATH_TO_EMULATOR_DEBUG_APK
```

หยุด Firebase Emulator แล้วแก้โปรไฟล์/SOS: ต้องยังอยู่ใน Room/PENDING; เปิด server อีกครั้งและกด retry: ต้องเป็น Synced หลัง server ยืนยัน ห้ามใช้บัญชี/รหัสผ่านจริงใน Emulator

## ไม่อยู่ในหลักฐานการทดสอบรอบนี้

Google OAuth จริง, Phone Auth, Firestore production, background radio reliability/Doze หลายชั่วโมง, OEM battery restrictions, physical range, GPS กลางแจ้ง, disk-full จริง และ rescue operational readiness
