# ลบบัญชีและสมัครใหม่

หน้า **โปรไฟล์ → บัญชีและการซิงก์ข้อมูล → ลบบัญชีถาวร** แสดงบัญชีที่จะลบและผลกระทบก่อนยืนยัน บัญชีจริงยืนยันด้วย Google เดิม ส่วนรุ่น Emulator ยืนยันรหัสผ่าน หากยกเลิก เลือกบัญชีอื่น หรือยืนยันตัวตนไม่ผ่าน จะไม่ลบบัญชีหรือข้อมูลในเครื่อง ต้องปิด SOS และหยุดแชร์ตำแหน่งสดก่อน

หลัง Firebase ยืนยันการลบ แอปหยุด session เดิม กลับไปใช้ผู้ใช้ชั่วคราว ล้างตาราง Room ของบัญชีนั้น ไฟล์แนบ/แคช กุญแจลงนามและแชต การตั้งค่าตำแหน่ง/แจ้งเตือน และ mapping บัญชี การล้างในเครื่องที่ค้างหลังบันทึก marker จะลองต่อในการ initialize ครั้งถัดไป ข้อมูลบัญชีอื่นและผู้ใช้ชั่วคราวแยกเก็บไว้ตามเดิม

Google เดิมหรืออีเมลเดิมสมัครใหม่ได้ โดย Firebase ออก UID ใหม่ ประวัติเดิมไม่กลับมา และไม่มีการลบบัญชี Google ของผู้ใช้ ปุ่มออกจากบัญชีและลบโปรไฟล์ยังมีความหมายเดิม

## ข้อมูล Cloud

`deleteAccountData` เป็น Firebase Auth `onDelete` trigger รุ่น 1 ใน `asia-southeast1` ใช้ Admin SDK ลบ `users/{uid}` แบบ recursive (รวมอุปกรณ์ SOS, Nearby backups และ push tokens) และไฟล์ `nearby/{uid}/` โดยอ้างอิง UID จาก event เท่านั้น ลองใหม่ได้หากทำงานค้าง บัญชีที่สมัครใหม่มี UID ต่างจากบัญชีเก่า จึงไม่ถูกลบจาก event เก่า

Cloud cleanup ทำงานตามหลัง ไม่ต้องให้โทรศัพท์เปิดแอปค้างไว้ ข้อความ/ไฟล์ในห้องสนทนาร่วม สำเนา SOS/แชตที่ส่งถึงผู้รับแล้ว และข้อมูลบนอุปกรณ์อื่นไม่ได้ถูกลบย้อนหลัง ไม่ใช่ระบบลบสำเนาจากทุกอุปกรณ์หรือข้อมูลสำรองภายนอก

เผยแพร่เฉพาะฟังก์ชันนี้:

```powershell
node node_modules/firebase-tools/lib/bin/firebase.js deploy --config firebase.cloud.json --only functions:push:deleteAccountData --project sosapp-8a3ef --non-interactive --force
```

`--force` ยืนยัน retry policy ของ trigger ใหม่ ใช้ตัวกรองเฉพาะฟังก์ชัน ไม่ลบฟังก์ชันเดิม การ deploy ไม่ลบบัญชีใด ๆ การล้างจะเกิดเมื่อได้รับเหตุการณ์ลบบัญชีในภายหลัง

## การตรวจสอบ

- `AccountDeletionTest`: รหัสผ่านผิด, Google คนละบัญชี, SOS/ตำแหน่งสด, ลบ Auth จริงใน Emulator, ล้างข้อมูลบนเครื่อง, สมัครอีเมล/Google เดิมอีกครั้งได้ UID ใหม่
- `AccountDeletionUiTest`: ปุ่มแสดงเฉพาะผู้ลงชื่อเข้าใช้, หน้าต่างยืนยัน, ยกเลิก, กดลบ และสมัครใหม่ผ่าน UI
- `AccountWorkspaceTest`: กู้ขั้นตอนล้างข้อมูลที่ค้างหลังเปิด store ใหม่ และไม่ลบข้อมูลบัญชีอื่น/guest
- `AuthSwitchTest`, `AuthSwitchUiTest`: การออกจากระบบและกลับบัญชีเดิมยังคืนประวัติตามเดิม
- `functions/test/account-deletion.integration.test.js`: ลบเอกสารหลายระดับ/ไฟล์จริงใน Emulator, retry หลัง Storage ล้มเหลว, ไม่แตะข้อมูลของ UID ใหม่

ทดสอบ backend เมื่อเปิด Firebase Auth/Firestore/Storage Emulators แล้ว:

```powershell
$env:FIRESTORE_EMULATOR_HOST='127.0.0.1:8080'
$env:STORAGE_EMULATOR_HOST='http://127.0.0.1:9199'
node --test functions/test/*.test.js
```

Google provider ทดสอบด้วย token จำลองใน Auth Emulator เท่านั้น ยังต้องตรวจหน้าต่าง Google Credential Manager ด้วยบัญชีจริงบนอุปกรณ์เมื่อทดสอบรุ่น Cloud

อ้างอิง: [Firebase Android: ลบบัญชีและยืนยันตัวตน](https://firebase.google.com/docs/auth/android/manage-users#delete_a_user), [Firebase Auth triggers รุ่น 1](https://firebase.google.com/docs/functions/1st-gen/auth-events)
