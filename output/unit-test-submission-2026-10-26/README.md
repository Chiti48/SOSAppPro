# ผลการทำ Unit Test — SOSAppPro

ชื่อผู้จัดทำ: ........................................
รหัสนักศึกษา: ........................................
รายวิชา / กลุ่มเรียน: ........................................

## ขอบเขต

ทดสอบ logic ของแอป Android ด้วย Kotlin และ JUnit 4 จาก `app/src/test/java` โดยใช้ Gradle task `:app:testOfflineDebugUnitTest` บน JVM ไม่ต้องเชื่อมต่อโทรศัพท์ ชุดนี้ไม่รวม UI test และ integration test ใน `app/src/androidTest` และไม่ได้ยืนยันการทำงานของ Firebase หรืออุปกรณ์จริง

นับ 1 ฟังก์ชันที่มี `@Test` เป็น 1 เคส แม้ภายในมีหลาย assertion หรือมี loop ก็ยังนับเป็นเคสเดียว

## วิธีรันด้วยตนเองและเก็บหลักฐาน

เปิด PowerShell ในโฟลเดอร์โปรเจกต์แล้วรัน:

```powershell
cd C:\Users\gtsgr\SOSAppPro
powershell -NoProfile -ExecutionPolicy Bypass -File .\gradlew.ps1 :app:testOfflineDebugUnitTest --rerun-tasks --console=plain
```

ต้องมี JDK, Android SDK และ dependencies ของโปรเจกต์ โดยโปรเจกต์นี้ตั้ง SDK ผ่าน `local.properties` ไว้แล้ว การรันครั้งแรกอาจต้องดาวน์โหลด dependencies

หลังรันเสร็จ เปิด HTML report ที่สร้างจากการรันครั้งใหม่:

```powershell
Start-Process "$env:LOCALAPPDATA\SOSAppPro\build\app\reports\tests\testOfflineDebugUnitTest\index.html"
```

ถ้าต้องการรันเฉพาะเคส ใช้ชื่อเต็มของคลาสและเมธอดตาม `CASE-RESULTS.md` เช่น:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\gradlew.ps1 :app:testOfflineDebugUnitTest --tests 'com.sosapppro.ui.SosStatusTest.expiryOverridesConnectionAndActiveFlagAtExactBoundary' --rerun-tasks --console=plain
```

## ไฟล์สำหรับส่งอาจารย์

- `TEST-CODE.md` — โค้ด test ต้นฉบับครบทุกคลาส พร้อมชื่อไฟล์
- `source/` — สำเนาไฟล์ Kotlin ของ unit test ต้องรันในโปรเจกต์ SOSAppPro เพราะอ้างอิงโค้ดแอป
- `CASE-RESULTS.md` — รายการแต่ละเคส สิ่งที่ตรวจสอบ ผลจริง และคำสั่งรันแยกเคส
- `gradle-output.txt` — output จริงของ Gradle
- `test-case-output.txt` — สรุปผลรายเคสที่อ่านจาก JUnit XML จริง ไม่ใช่ log รายเคสที่ Gradle พิมพ์โดยตรง
- `junit-xml/` — ผลรายเคสต้นฉบับจาก Gradle
- `html-report/index.html` — รายงาน HTML พร้อมไฟล์ประกอบ

ตามโจทย์ที่อนุญาตให้ส่ง “ภาพแคปจาก terminal หรือ output” สามารถแนบไฟล์ output พร้อมโค้ดได้ หากต้องการภาพประกอบ ให้เปิด `test-case-output.txt` ใน terminal ด้วยคำสั่งด้านล่าง แล้วแคปให้เห็นรายชื่อเคสและยอดรวม และแคปหน้ารายงาน HTML เพิ่มได้:

```powershell
Get-Content .\output\unit-test-submission-2026-10-26\test-case-output.txt
```

เติมข้อมูลนักศึกษาด้านบนก่อนส่ง และแนบโฟลเดอร์นี้ทั้งชุดหรือไฟล์ ZIP ที่จัดเตรียมไว้ รายงานและ output ในชุดส่งเป็นหลักฐานของรอบที่จัดเตรียมเท่านั้น หากแก้โค้ดแล้วรันใหม่ให้ใช้รายงานของรอบใหม่
