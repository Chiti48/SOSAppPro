# Push — รุ่น 0.10.1

ใช้ Firebase Cloud Messaging แบบ data message และ Cloud Functions รุ่น 2 ใน `asia-southeast1` ของโปรเจกต์เดิม `sosapp-8a3ef` ไม่ใส่ server credential ลงใน APK

- `pushChatMessage`: เมื่อข้อความใหม่บันทึกในห้อง Cloud ส่งเฉพาะสมาชิกห้องที่ไม่ใช่ผู้ส่ง ทั้งข้อความและชื่อไฟล์แนบ จำกัดขนาดข้อความตัวอย่างให้พอดีกับ FCM
- `pushSosUpdate`: เมื่อ SOS ต้นทางซิงก์ขึ้น Cloud ส่งเฉพาะบัญชีที่ลงทะเบียนด้วยลายเซ็นของ SOS ที่เคยได้รับแล้ว ตรวจรหัสคำขอ อุปกรณ์ ผู้ลงนาม และวันสร้างก่อนส่ง ไม่เปิดเผย SOS ให้ทุกบัญชี
- ผู้รับ SOS ต้องเข้าสู่ Cloud และเชื่อมต่ออย่างน้อยครั้งหนึ่งหลังรับคำขอเพื่อบันทึกการติดตาม ต้นทางต้องซิงก์อัปเดตขึ้น Cloud ด้วย ผู้ใช้ที่ไม่เข้าสู่ Cloud ยังรับผ่าน Nearby ตามเดิม
- FCM ปลุกงาน WorkManager แบบ expedited ให้ประมวลผลข้อมูลในเครื่อง ไม่ดาวน์โหลดไฟล์แนบใน callback; แตะแจ้งเตือนเปิดห้องหรือคำขอเดิม
- เก็บรหัสข้อความที่แจ้งแล้วในเครื่อง ป้องกันแจ้งซ้ำจาก FCM, Firestore listener และการส่งใหม่ของเซิร์ฟเวอร์ ส่วน SOS ใช้ revision และลายเซ็นเดิม
- ตรวจ UID ปัจจุบันก่อนแสดง Push ป้องกันแจ้งข้ามบัญชี ทะเบียน token อ่าน/เขียนได้เฉพาะเจ้าของและเซิร์ฟเวอร์ ลบ token ที่ FCM แจ้งว่าใช้ไม่ได้ และไม่ส่งให้ทะเบียนที่ไม่ได้อัปเดตเกิน 30 วัน

## ข้อจำกัด

ต้องมี Google Play services อินเทอร์เน็ต บัญชี Cloud และอนุญาตแจ้งเตือน การกดบังคับหยุด (force-stop) ทำให้ต้องเปิดแอปใหม่ก่อนรับ Push ข้อจำกัดแบตเตอรี่ของผู้ผลิตหรือ Doze อาจทำให้ล่าช้า ไม่ใช้ Push เป็นหลักฐานว่ามีเจ้าหน้าที่รับเรื่องแล้ว Nearby ยังต้องมีบริการและเส้นทางเครือข่ายใกล้ตัว

Cloud Functions มีค่าใช้จ่ายตามการใช้งานของโปรเจกต์ ตั้ง `maxInstances: 5` และหมดอายุข้อความไม่เกิน 24 ชั่วโมง ฟังก์ชันส่งซ้ำเมื่อข้อผิดพลาดชั่วคราว โดยแอปป้องกันข้อความซ้ำ

## การทดสอบและเผยแพร่

`node --test functions/test/*.test.js` ตรวจผู้รับ ลายเซ็นปลอม ข้ามคำขอ และขนาด UTF-8

`tests/push.rules.test.mjs` ตรวจสิทธิ์ทะเบียนและข้อมูลติดตามผ่าน Firebase Emulator ร่วมกับชุดทดสอบสิทธิ์เดิม

`PushNotificationTest` ตรวจ Push/Firestore ไม่เตือนซ้ำ บัญชีอื่น ออกจากบัญชี ข้อความหมดอายุ และ SOS ที่ลงนามถูกต้องเท่านั้น

```powershell
cd functions
npm ci
cd ..
npx -y firebase-tools@latest deploy --config firebase.cloud.json --only functions:push,firestore:rules --project sosapp-8a3ef --non-interactive --force
```

`--force` ยืนยัน failure-policy retry ของฟังก์ชันใหม่ ไม่ใช้ลบข้อมูลผู้ใช้

กฎสิทธิ์ส่วน Push เป็นต้นแบบที่จำกัดข้อมูลไว้กับเจ้าของบัญชีและตรวจรูปแบบก่อนเขียน และมีการทดสอบกรณีปฏิเสธการเข้าถึง ควรตรวจทานเพิ่มเติมก่อนเปิดใช้ในวงกว้าง

อ้างอิง: [รับ FCM บน Android](https://firebase.google.com/docs/cloud-messaging/android/receive-messages), [ลำดับความสำคัญของข้อความ](https://firebase.google.com/docs/cloud-messaging/android-message-priority), [Firestore triggers](https://firebase.google.com/docs/functions/firestore-events)
