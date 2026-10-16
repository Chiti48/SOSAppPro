# SOSAppPro — UI review, 14 October 2026

ปรับทั้งห้าหน้าด้วยสีตามความหมาย: SOS แดง, Nearby น้ำเงิน, สำเร็จ/พร้อมช่วยเหลือเขียว, รอดำเนินการส้ม พร้อมพื้นขาวและเทาอ่อน

| หน้าจอ | สิ่งที่ปรับ | ภาพจาก Android Emulator |
|---|---|---|
| ภาพรวม | แผงสถานะรวม, Hero SOS, เมนู SOS ตรงกลาง, Badge คิว, Feed ก่อนรายชื่ออุปกรณ์ | [ภาพรวม](C:/Users/gtsgr/SOSAppPro/output/verification/vibrant-ui/screenshots/01-home.png) |
| สร้าง SOS | หมวดหมู่ 2×2, GPS อัตโนมัติเมื่อมีสิทธิ์, ปุ่มยืนยันสีแดง, แยกประวัติ | [แบบฟอร์ม](C:/Users/gtsgr/SOSAppPro/output/verification/vibrant-ui/screenshots/02-sos.png), [ประวัติ](C:/Users/gtsgr/SOSAppPro/output/verification/vibrant-ui/screenshots/09-sos-history.png) |
| คิวซิงก์ | Nearby และ Cloud สองช่องทางอิสระ, รายละเอียดคำขอ/เวลา/รุ่น/เหตุผลค้าง | [คิวซิงก์](C:/Users/gtsgr/SOSAppPro/output/verification/vibrant-ui/screenshots/04-sync.png) |
| แชต | แบนเนอร์ Nearby, Avatar ตามการเชื่อมต่อตรง, บับเบิลน้ำเงิน, แตะสถานะดูรายละเอียด, ความคืบหน้ารับไฟล์จากจำนวนไบต์จริง | [กล่องข้อความ](C:/Users/gtsgr/SOSAppPro/output/verification/vibrant-ui/screenshots/unified-inbox.png), [บทสนทนา](C:/Users/gtsgr/SOSAppPro/output/verification/vibrant-ui/screenshots/offline-conversation.png) |
| โปรไฟล์ | Rescue ID เปลี่ยนสีตามสถานะพร้อมช่วยเหลือที่บันทึกแล้ว | [โปรไฟล์](C:/Users/gtsgr/SOSAppPro/output/verification/vibrant-ui/screenshots/05-profile.png) |

**ผลตรวจสอบ**

- Build Cloud Debug, Emulator Debug และ Android Test APK สำเร็จ
- Unit tests: 9 ผ่าน
- UI tests รอบสุดท้าย: 9 ผ่าน รวมโปรไฟล์/เปิดและปิด SOS, ประวัติ, ลำดับปัดเมนู, สถานะสำรอง Cloud ที่แยกจากการส่งถึงผู้รับ, แชตและการตั้งค่า
- เพิ่มการตรวจจอ 320dp ที่ขนาดตัวอักษร 150%: 1 ผ่าน ปุ่มหลักเลื่อนถึงได้และชื่อเมนูขึ้นสองบรรทัดได้
- ตรวจภาพหน้าจอปกติและตัวอักษรใหญ่ด้วยสายตา
- Android Lint ผ่าน ไม่มี error; มี 35 warnings รวมคำเตือนเดิมในโครงการ
- git diff --check ผ่าน

[บันทึก build](C:/Users/gtsgr/SOSAppPro/output/verification/vibrant-ui/build.txt) · [ผล UI tests รอบสุดท้าย](C:/Users/gtsgr/SOSAppPro/output/verification/vibrant-ui/instrumentation-final.txt) · [ผลจอเล็ก](C:/Users/gtsgr/SOSAppPro/output/verification/vibrant-ui/small-screen.txt) · [ภาพจอเล็ก](C:/Users/gtsgr/SOSAppPro/output/verification/vibrant-ui-small/screenshots/06-large-text.png)

รอบแรกติดปัญหาโฟลเดอร์ภาพบน external storage และหน้าต่างขอสิทธิ์ระบบ จึงใช้พื้นที่ภายในแอปและเตรียมสิทธิ์บน Emulator แล้วตรวจซ้ำ การทดสอบโปรไฟล์เคย timeout ในการรันต่อท้ายหลายคลาส; ผ่านเมื่อรันแยกและในการรันชุดสุดท้ายโดยเริ่มจาก flow นี้

**ขอบเขตและข้อจำกัด**

- ใช้ข้อมูลเดิม ไม่เพิ่มข้อมูลสุขภาพหรือเปลี่ยน protocol/storage schema
- การรับรู้เส้นทาง Mesh ใช้สถานะจริงที่มีอยู่ จึงไม่แสดงว่าเชื่อมต่อผ่านตัวกลางเมื่อไม่มีหลักฐาน
- ความคืบหน้าไฟล์แสดงจากข้อมูลในเครื่อง; ยังไม่ได้ทดสอบ UI รับไฟล์แบบสดระหว่างโทรศัพท์จริงในรอบนี้
- ไม่ได้ทดสอบการส่ง Cloud/เครือข่ายระหว่างอุปกรณ์จริงในรอบนี้ และไม่ได้ติดตั้ง APK ลงโทรศัพท์ที่เชื่อมต่อ
- APK ยังคงเวอร์ชันเดิม 0.9.0; เปลี่ยนชื่อไฟล์ผลลัพธ์เพื่อแยกชุด UI ใหม่

[APK สำหรับทดลองบนโทรศัพท์ — Cloud Debug](C:/Users/gtsgr/SOSAppPro/output/apk/SOSAppPro-vibrant-ui-cloud-debug.apk)

[APK สำหรับ Firebase Emulator](C:/Users/gtsgr/SOSAppPro/output/apk/SOSAppPro-vibrant-ui-emulator-debug.apk)
