# อัปเดต SOSAppPro ลงโทรศัพท์ด้วยตัวเอง

ใช้โปรเจกต์ `C:\Users\gtsgr\SOSAppPro` บนคอมเครื่องนี้ มี Android Studio/SDK และ `cloud.properties` ตั้งค่า Firebase ไว้แล้ว

1. ต่อโทรศัพท์ด้วยสาย USB ที่รับส่งข้อมูลได้ และปลดล็อกหน้าจอ
2. เปิด **ตัวเลือกสำหรับนักพัฒนา → การแก้ไขข้อบกพร่อง USB (USB debugging)** ถ้ามีหน้าต่างขออนุญาตคอมพิวเตอร์ ให้กดอนุญาต
3. เปิด PowerShell หรือ Terminal ใน Android Studio แล้วรัน:

```powershell
cd C:\Users\gtsgr\SOSAppPro
.\scripts\update-phone.ps1
```

สคริปต์จะตรวจว่ามีอุปกรณ์พร้อมใช้งานเพียงเครื่องเดียว สร้างแอปรุ่น `cloudDebug` จากโค้ดล่าสุด ติดตั้งด้วย `adb install -r` เพื่อเก็บข้อมูลเดิม เปิดแอป และแสดงเลขเวอร์ชัน ถ้า build ไม่ผ่านจะหยุดก่อนติดตั้ง

## ถ้าต่อหลายเครื่องหรือมี Emulator เปิดอยู่

ดูหมายเลขอุปกรณ์ แล้วเลือกเครื่องที่จะอัปเดตอย่างเจาะจง:

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" devices -l
.\scripts\update-phone.ps1 -Serial 15728100670086M
```

ตัวอย่างนี้เป็น vivo V2050 ให้เปลี่ยนหมายเลขเมื่อใช้โทรศัพท์เครื่องอื่น

## ตรวจว่าติดตั้งสำเร็จ

- Terminal แสดง `BUILD SUCCESSFUL` ตามด้วย `Success` และ `versionName`
- แอป **SOSAppPro** เปิดบนโทรศัพท์ รุ่น Firebase จริงไม่มีคำว่า Test ต่อท้ายชื่อ
- เปิดอินเทอร์เน็ตบนโทรศัพท์เพื่อใช้แชตและอัปโหลดไฟล์ ถ้าเป็นเครื่องใหม่ ให้ผูกบัญชี Google ในหน้าโปรไฟล์

## เมื่อพบปัญหา

- `unauthorized`: ปลดล็อกโทรศัพท์และกดอนุญาต USB debugging
- ไม่มีอุปกรณ์: ตรวจสาย/พอร์ต USB และการตั้งค่า USB debugging
- มีหลายอุปกรณ์: ใช้ `-Serial` ตามตัวอย่าง
- `INSTALL_FAILED_UPDATE_INCOMPATIBLE`: ลายเซ็นแอปไม่ตรงกัน ให้ใช้คีย์เดิมในการ build อย่าถอนการติดตั้งเพื่อแก้ เพราะข้อมูลในเครื่องจะหาย
- `INSTALL_FAILED_VERSION_DOWNGRADE`: กำลังติดตั้งรุ่นเก่ากว่าบนเครื่อง ให้ใช้โค้ดรุ่นใหม่กว่า

APK ที่ build แล้วอยู่ที่ `%LOCALAPPDATA%\SOSAppPro\build\app\outputs\apk\cloud\debug\app-cloud-debug.apk` การอัปเดตด้วยสคริปต์นี้ไม่ล้างข้อมูลหรือออกจากบัญชีเดิม และไม่ได้ deploy Firebase rules; หากเปลี่ยน rules ต้อง deploy แยก
