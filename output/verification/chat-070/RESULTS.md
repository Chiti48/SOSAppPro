# ผลตรวจ SOSAppPro 0.7.0 — 12 ตุลาคม 2026

## ผลสุดท้าย

| การตรวจ | ผล | หลักฐาน |
|---|---|---|
| JVM unit tests | 7 ผ่าน, 0 ล้มเหลว | `TEST-com.sosapppro.domain.ChatInvitesTest.xml`, `TEST-com.sosapppro.domain.ProtocolTest.xml` |
| Android instrumentation | 28 ผ่าน, 0 ล้มเหลว/ข้าม บน vivo V2050 Android 13 | `android-tests.xml`, `release-verification.log` |
| Firebase Rules Emulator | 10 ผ่าน, 0 ล้มเหลว | `rules-tests.log` |
| Cloud lint | 0 errors, 30 warnings | `lint-results.xml` |
| Cloud debug APK | BUILD SUCCESSFUL | `release-verification.log` |
| Rules dry run | Firestore และ Storage compile ผ่าน | `rules-dry-run.log` |
| Rules deployment | เผยแพร่ทั้งสองบริการใน `sosapp-8a3ef` สำเร็จ | `rules-deploy.log` |
| ตรวจ rules ที่ใช้งานจริงหลัง deploy | ตรงกับไฟล์ใน workspace ทั้ง Firestore/Storage | `rules-verified.log`, `*-after.rules` |
| ติดตั้ง APK บนเครื่องที่ต่อ USB | install -r สำเร็จ รุ่น 0.7.0 / versionCode 8 | `install.log`, `installed-version.txt` |
| เปิดแอปจริงหลังติดตั้ง | Activity status ok | `launch.log` |

คำสั่งตรวจชุดสุดท้าย:

```powershell
.\gradlew.ps1 :app:testEmulatorDebugUnitTest :app:connectedEmulatorDebugAndroidTest :app:lintCloudDebug :app:assembleCloudDebug --console=plain
```

ไม่ได้ถอนการติดตั้งหรือล้างข้อมูลแอปหลัก การทดสอบใช้ package `.emulator` และ Firebase Emulator แยกจากบัญชีจริง

## สิ่งที่ยืนยันด้วยการทดสอบ

- รหัสเชิญ UUID ตัวพิมพ์ใหญ่และข้อความแชร์ทั้งชุดเข้าร่วมได้ ปฏิเสธรหัสผิด/หลายรหัส ห้องถูกเก็บใน Room ก่อนคืนค่าการเข้าร่วม
- `ChatInviteUiTest`: สร้างสองบัญชีทดสอบ สร้างห้องจากบัญชีแรก วางคำเชิญผ่าน UI ของบัญชีที่สอง กดยืนยันและส่งข้อความ จากนั้นบัญชีแรกอ่านข้อมูลที่ตรงกันจาก Firestore Emulator server
- `UnifiedChatUiTest`: ห้อง Cloud และ Nearby ปรากฏใน inbox เดียว เปิดรหัสเชิญได้ ปุ่มเครื่องมือทั้งห้าเปิดใช้งาน เมนู + แสดงเอกสาร/ตำแหน่ง/ผู้ติดต่อ การเลือกสติกเกอร์ยังไม่ส่งจนกดปุ่มส่ง
- `DirectMediaTest`: ส่งไฟล์จำลองหลาย chunk, packet อยู่ในขอบเขต transport, receiver เริ่มใหม่แล้วรับต่อจาก offset, รับ chunk ซ้ำไม่ต่อข้อมูลซ้ำ, ตรวจ SHA-256 ก่อน ACK, ข้อมูลเสียหายไม่แสดงว่าส่งสำเร็จ, ปฏิเสธ node ที่ไม่ได้รับรอง
- ชุดเดิมยังผ่าน: Room migration, การแยกบัญชี, direct chat ACK/identity binding, Cloud integration/ไฟล์, SOS/offline flows และ layout เมื่อเปิดแป้นพิมพ์
- Rules tests ตรวจสมาชิกและเจ้าของเดิม รวมถึงชนิดไฟล์ใหม่ การอ่านข้ามบัญชี/ห้อง และปฏิเสธ HTML/SVG/APK

ตรวจภาพด้วยสายตาจาก `screenshots/unified-inbox.png`, `composer-more.png`, `unified-conversation.png`: รายการทั้งสองชนิดอยู่หน้าเดียว ปุ่มเครื่องมือครบ เมนูอ่านได้ และสติกเกอร์แสดงในบับเบิลพร้อมสถานะรอส่ง

## ขอบเขตที่ยังไม่ยืนยัน

มีโทรศัพท์ที่ต่อใช้งานเพียงเครื่องเดียว การทดสอบ protocol จำลองไม่ยืนยันการส่งไฟล์ผ่านวิทยุ Nearby ระหว่างโทรศัพท์จริงสองเครื่อง ความเร็ว ระยะทาง หรือพฤติกรรมเมื่อจอดับ ยังไม่ได้ถ่ายสภาพแวดล้อม บันทึกเสียงจริง อ่านผู้ติดต่อส่วนตัว หรือส่งพิกัดจริงของเจ้าของเครื่องเพื่อทดสอบเครื่องมือใหม่ และยังไม่ได้ทดสอบคำเชิญด้วยบัญชี Google จริงสองบัญชีในรอบนี้

ขั้นตอนทดสอบต่ออยู่ใน [คู่มือแชต](../../../docs/CHAT_070_TH.md) ทั้งสองเครื่องต้องใช้ 0.7.0 ขึ้นไปสำหรับไฟล์ Nearby

## ไฟล์ติดตั้ง

`output/apk/SOSAppPro-0.7.0-cloud-debug.apk`

SHA-256:

```text
2F3586CD4C5087C5F044F2DDC8A50534FA8B0D81FC89F0E2243C2D2D475B7002
```

ไฟล์ logs ก่อนหน้าบันทึกการแก้ตัวทดสอบจับภาพและการกด Back; ผลยืนยันสุดท้ายคือ `release-verification.log` และ `android-tests.xml`
