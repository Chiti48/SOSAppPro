# ผลตรวจ SOSAppPro 0.9.0

วันที่ 14 ตุลาคม 2026 (Asia/Bangkok) · สาขา `codex/complete-offgrid` · versionCode 12 · Room schema 4

## งานที่เสร็จในรอบนี้

- Nearby ประกาศสถานะผู้ช่วยเหลือพร้อมลายเซ็น เวลาอัปเดต อายุ 5 นาที และปุ่มเปิดแชตตาม node ID
- ปุ่ม SOS บันทึกทันที เริ่มขอสิทธิ์/เปิดเครือข่าย และอ่านพิกัดอัตโนมัติ โดยไม่ขวางการบันทึกเมื่อ GPS ยังไม่พร้อม
- แชต/ไฟล์เข้ารหัสผ่านตัวกลาง มีคิวถาวร จำกัด hops/TTL ตรวจลายเซ็นและ checksum รับไฟล์ต่อได้ และแยกใบรับจากตัวกลางออกจาก ACK ผู้รับ
- คิวที่เตรียมซองเสร็จแล้วไม่กั้นข้อความใหม่ แม้มีมากกว่า 50 ข้อความรอผู้รับ คืนพื้นที่ซองต้นทางหลังได้รับ ACK โดยไม่ลบประวัติ/ไฟล์
- สำรองข้อความและไฟล์ Nearby ที่รับครบลง Cloud ของเจ้าของบัญชี แบบ idempotent มี server receipt และสถานะรอ/สำรองแล้ว/ข้อผิดพลาดใน UI
- ย้ายฐานข้อมูล 3 → 4 โดยรักษาแชตเดิม และแก้ลำดับ Gradle ให้ migration tests ใช้ schema ที่เพิ่งสร้าง

## หลักฐานการตรวจ

| รายการ | ผล |
|---|---|
| Android tests ชุดรวม | 28 ผ่าน, 0 ข้าม, 0 ล้มเหลว — [final-verification.log](final-verification.log) |
| Mesh หลังปรับคิว/คืนพื้นที่ | 6 ผ่าน, 0 ข้าม, 0 ล้มเหลว — [queue-final.log](queue-final.log); ซ้ำ 5 จากชุดก่อน จึงรวม 29 กรณีไม่ซ้ำ |
| JVM unit tests | 9 ผ่าน จาก ProtocolTest, LocationPointTest, ChatInvitesTest |
| Firebase Rules Emulator | 13 ผ่าน, 0 ล้มเหลว — [rules-tests.log](rules-tests.log) |
| Android Lint | 0 errors, 35 warnings; ส่วนใหญ่ dependency updates, API attributes และคำแนะนำรูปแบบ API |
| APK Cloud / Offline / Emulator Debug | สร้างสำเร็จ รุ่น 0.9.0 code 12; [SHA-256](apk-sha256.json) |
| กฎ Firebase จริง | dry-run และ deploy `firestore:rules,storage` สำเร็จที่ `sosapp-8a3ef` — [rules-deploy.log](rules-deploy.log) |
| อัปเดตโทรศัพท์ | vivo V2050 / Android 13, `adb install -r` สำเร็จจาก 0.8.1 → 0.9.0 ไม่ถอนแอป/ไม่ล้างข้อมูล เปิดหน้าภาพรวมได้ — [phone-update.log](phone-update.log), [ภาพหลังอัปเดต](phone-smoke.png) |

ชุด Android ตรวจข้อความ/ไฟล์ A → B → C จำลอง, ตัวกลางเก็บข้อมูลข้ามการเปิดฐานข้อมูลใหม่, ผู้ส่งไม่อยู่ขณะส่งต่อ, แพ็กเก็ตสลับลำดับ/ซ้ำ, ไฟล์บางส่วนไม่ตรงขอบ chunk, ACK ปลอม, หมดอายุ/hops, Android Keystore จริง, การเปิดแชตจากผู้ช่วย, สถานะเก่า, กด SOS ครั้งเดียวพร้อมพิกัดจำลอง, แจ้งเตือน/แตะ SOS, migration, แยกบัญชี และสำรองไฟล์กับ Firebase Emulator

ผล Cloud ตรวจ server ไม่พร้อมแล้วไม่แสดง Synced, ลองส่งซ้ำหลัง server commit โดยไม่สร้างรายการใหม่/เปลี่ยน serverAt, ดาวน์โหลดไบต์ตรงกับต้นฉบับ และปฏิเสธการอ่าน/อัปโหลดของบัญชีอื่น Cloud backup ไม่ทำให้ข้อความมีสถานะผู้รับบันทึกแล้ว

log รอบทดลองก่อนแก้ยังเก็บไว้เพื่อย้อนตรวจ ข้อทดสอบ UI เดิมพบตัวเลือกสถานะมากกว่าหนึ่งการ์ดและจังหวะคีย์บอร์ด; migration test รอบหนึ่งบรรจุ schema เก่าจากลำดับ build ทั้งหมดแก้และตรวจผ่านในผลท้ายข้างต้น

## ขอบเขตหลักฐานและงานที่ต้องทดสอบภายหลัง

ทดสอบ Android บนโทรศัพท์จริง **หนึ่งเครื่อง** และจำลอง peers/เส้นทางด้วยฐานข้อมูลแยก ไม่ใช่หลักฐานว่าวิทยุ A–B–C ทำงานจริงระหว่างสามเครื่อง ยังต้องตรวจระยะ การตัดต่อเครือข่าย การพักจอ/แบตเตอรี่ ประสิทธิภาพไฟล์ใหญ่ และ Android ต่างรุ่นตาม [รายการตรวจรับ 2–3 เครื่อง](../../../docs/OFFGRID_090_TH.md)

การสำรอง Cloud เป็นสำเนาส่วนตัว ไม่ใช่ระบบกู้คืนข้ามเครื่องหรือ public rescue gateway ซองแชตมีการเข้ารหัสถึงผู้รับ แต่ไม่มี forward secrecy และยังไม่ผ่านการตรวจคริปโตจากภายนอก กฎ Firebase เป็นต้นแบบที่ตรวจด้วย Emulator และ compiler แล้ว ควรตรวจทานก่อนเผยแพร่วงกว้าง ดู [การตรวจสิทธิ์และขอบเขต](cloud-model-review.md)

รุ่นนี้พร้อมสำหรับการตรวจรับรอบถัดไป ยังไม่อ้างว่าพร้อมใช้ในเหตุฉุกเฉินจริงหรือเสร็จ 100% ทางภาคสนาม

## ไฟล์ส่งมอบ

- [SOSAppPro 0.9.0 Cloud Debug](../../apk/SOSAppPro-0.9.0-cloud-debug.apk) — ใช้จริงบนโทรศัพท์ที่มี Google Play services; Nearby ใช้ออฟไลน์ได้ ส่วน Cloud ใช้อินเทอร์เน็ต
- [Offline Debug](../../apk/SOSAppPro-0.9.0-offline-debug.apk) — ไม่สร้าง Firebase client
- [Emulator Debug](../../apk/SOSAppPro-0.9.0-emulator-debug.apk) — ใช้เฉพาะ Firebase Emulator บนคอมพิวเตอร์

โค้ดรุ่นนี้พัฒนาบนสาขา `codex/complete-offgrid` สำหรับรวมเข้า `main`; ผลตรวจข้างต้นอ้างอิงซอร์สรุ่น 0.9.0 ก่อนรวมสาขา
