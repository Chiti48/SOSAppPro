# P1 fixes — 7 พฤศจิกายน 2569

รุ่น 0.10.12 (25)

- งาน Chat upload/download, history load, read receipt และ Nearby backup ไม่ถือ accountGate ระหว่าง network I/O ใช้ AccountTransfers ให้ทำพร้อมกันได้ การ sign-in/sign-out/delete account รอให้งานในบัญชีเดิมสิ้นสุดก่อนเปลี่ยน credentials; เมื่อยกเลิกการรอสลับบัญชีคืน permit ครบ ดาวน์โหลดมี timeout 90 วินาที และยกเลิก Storage upload เมื่อ coroutine สิ้นสุด
- Read receipts ที่เพิ่งเกิดส่งแยกจากคิวอัปโหลดไฟล์ มีคิวถาวรสำหรับ retry
- SOS quota นับเฉพาะ active/non-deleted/unexpired; direct chat quota นับเฉพาะยังไม่ delivered; presence quota นับที่ยังไม่หมดอายุ เก็บประวัติและข้อมูลป้องกัน replay ไว้ ไม่ลบข้อความเดิม การจัดเก็บประวัติระยะยาวและ paging ยังเป็นงาน P2 และพื้นที่ดิสก์จริงยังมีขีดจำกัด
- คืนเคส ACCEPTED/HELPING เข้าคิวข้อความยกเลิกใน transaction เดียวกับเปลี่ยนสถานะ กดซ้ำไม่ส่งซ้ำ การเปิดบันทึก DONE กลับเป็น NEW ไม่แจ้งยกเลิกความช่วยเหลือที่จบแล้ว UI ระบุว่าเข้าคิว มิใช่ส่งถึงแล้ว และเปิดช่องทาง Nearby ตาม flow ขอสิทธิ์เดิม
- Relay ใช้ START_STICKY; live location ใช้ START_REDELIVER_INTENT เพื่อคง workspace ที่ร้องขอและตรวจ target ก่อนเริ่มใหม่ ปุ่มหยุดยังใช้ START_NOT_STICKY ข้อความ notification relay ระบุว่ากำลังค้นหา ไม่รับรองว่ามีการเชื่อมต่อแล้ว

## ผลตรวจ

- Unit 31 ผ่าน รวม concurrent transfers และการยกเลิก account transition
- Instrumentation RescueRepository 6, AccountWorkspace 4, LocationService 1 ผ่าน; AuthSwitch 1 ผ่านหลังเริ่ม Firebase Emulator และตั้ง reverse ports (รอบแรก environment ไม่พร้อม)
- ChatIntegration + ChatReceipts 5 ผ่านหลังเพิ่ม readGate ป้องกันการ flush receipt ซ้อนกัน (รอบก่อนแก้พบ failure หนึ่งรายการ)
- รวม instrumentation ที่เลือก 17 กรณีผ่านหลังรันซ้ำเฉพาะส่วนที่แก้
- Lint ผ่าน ก่อนเปลี่ยนแยกส่ง receipt เพิ่มเติม
- รายละเอียด build และการทดสอบเพิ่มเติมอยู่ output/verification/p1-2026-11-07

## ขอบเขตที่ยังต้องทดสอบภาคสนาม

Android restart policy ไม่สามารถรับประกันการฟื้นจาก force-stop ของผู้ใช้/ผู้ผลิตได้ ยังต้องทดสอบ vivo ปิดจอ/ถอด USB ระยะยาวและมือถือ 2–3 เครื่องเพื่อยืนยันการส่งต่อหลัง process ตาย ไม่ได้ส่ง SOS หรือข้อความถึงบุคคลจริง และได้ deploy Firestore rules สำหรับฟีเจอร์อ่านแล้วไปยัง sosapp-8a3ef เมื่อ 7 พฤศจิกายน 2569 แล้ว (rules tests 17 ผ่าน; Firebase CLI ยืนยัน release สำเร็จ) การทดสอบใช้งานจริงสองเครื่องยังต้องตรวจเพิ่มเติม
