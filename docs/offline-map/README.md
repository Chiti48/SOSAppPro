# แผนที่ออฟไลน์กรุงเทพมหานครและปทุมธานี

แผนที่เริ่มต้นครอบคลุมกรุงเทพมหานครและปทุมธานีทั้งจังหวัด พร้อมพื้นที่ขอบเล็กน้อย ขอบเขต 100.25,13.15 ถึง 101.05,14.35 ระดับซูม 8–16 รองรับภาพรวมจังหวัด ถนน อาคาร แม่น้ำ และชื่อสถานที่ การซูมเกิน 16 เป็นการขยายภาพเดิม แผนที่นี้วาดจากข้อมูลจริง OSM แบบพื้นฐาน ไม่ใช่ฐานข้อมูลคำนวณเส้นทาง

แอปจะติดตั้งแพ็ก `bangkok-pathum-v2.mbtiles` และย้ายการเลือกจากแพ็ก มทร.ธัญบุรีเดิมไปแพ็กใหม่อัตโนมัติ แผนที่ที่ผู้ใช้นำเข้าเองและการเลือกแผนที่นำเข้าจะคงอยู่ ไฟล์อยู่ในพื้นที่ถาวรของแอป ไม่ต้องมีอินเทอร์เน็ตแม้เปิดครั้งแรก

แพ็กมี 44,597 tiles ขนาด 309,620,736 bytes (ประมาณ 310 MB หรือ 295 MiB) ครบทุกช่องในกรอบพื้นที่ทุกระดับซูม 8–16 ตรวจภาพ PNG ทุกแผ่นและ SQLite quick_check ผ่าน การติดตั้งครั้งแรกจะใช้พื้นที่เพิ่มสำหรับสำเนาแพ็กใน filesDir ของแอป

## แหล่งข้อมูลและสิทธิ์

- © OpenStreetMap contributors, ข้อมูลและ extract เผยแพร่ภายใต้ [ODbL 1.0](https://opendatacommons.org/licenses/odbl/1-0/)
- [OpenStreetMap copyright](https://www.openstreetmap.org/copyright)
- ข้อมูลดิบจาก [Geofabrik Thailand](https://download.geofabrik.de/asia/thailand.html) ดาวน์โหลดวันที่ 22 ตุลาคม 2026 ตรวจ checksum ก่อนประมวลผล ไม่ได้ดาวน์โหลดภาพจาก tile.openstreetmap.org
- `geofabrik-source.json` บันทึก URL, ขนาด, เวลาและ checksum ของข้อมูลต้นทาง รวมถึงเวลาข้อมูล OSM
- `bangkok-pathum-source.jsonl.gz` เป็น extract ที่ใช้สร้างแผนที่ มี geometry, OSM IDs และ tags ที่จำเป็น เผยแพร่ภายใต้ ODbL พร้อมแพ็กแผนที่
- `province-bounds.json` บันทึกขอบเขตจังหวัดจาก OSM โดยสคริปต์ตรวจว่ากรอบแพ็กครอบคลุมทั้ง TH-10 (กรุงเทพมหานคร) และ TH-13 (ปทุมธานี)
- ภาพที่สร้างใน MBTiles ให้ใช้และแจกจ่ายได้โดยคงเครดิต © OpenStreetMap contributors และการอ้างถึง ODbL
- MapLibre Native: [BSD-2-Clause](https://github.com/maplibre/maplibre-native/blob/main/LICENSE.md)

## เตรียมไฟล์หลัง clone

ไฟล์ `.mbtiles` และ extract `.jsonl.gz` มีขนาดใหญ่ จึงถูก ignore และเก็บเฉพาะในเครื่อง ไม่ใช้ Git LFS หลัง clone ต้องสร้างแพ็กตามขั้นตอนด้านล่าง หรือคัดลอก `bangkok-pathum.mbtiles` จากชุดไฟล์ที่เตรียมไว้ไป `app/src/main/assets/offline-map/` ก่อน build เพื่อให้แผนที่เริ่มต้นใช้งานได้

## สร้างใหม่

ติดตั้ง `osmium shapely pillow` ด้วย Python แล้วดาวน์โหลด `thailand-latest.osm.pbf` จาก Geofabrik ไป `.tool-cache/` พร้อมตรวจ MD5 ตามไฟล์ที่ผู้ให้บริการเผยแพร่ บันทึกข้อมูลต้นทางใน `geofabrik-source.json` จากนั้นรัน:

```powershell
python scripts/build-regional-map.py extract
python scripts/build-regional-map.py render --workers 2
```

สคริปต์ตรวจขอบเขตสองจังหวัดก่อนสร้างภาพ ประมวลผลเป็นกลุ่ม 4×4 tiles เพื่อไม่สร้างภาพทั้งจังหวัดในหน่วยความจำ ใช้ฟอนต์ Tahoma ที่ติดตั้งใน Windows ไม่แจกจ่ายไฟล์ฟอนต์ หากใช้ OS อื่นให้แก้พาธฟอนต์ในสคริปต์

ผลลัพธ์อยู่ที่ `app/src/main/assets/offline-map/bangkok-pathum.mbtiles` เขียนผ่านไฟล์ชั่วคราวแล้วแทนที่เมื่อสร้างครบ หากอัปเดตแพ็กที่ฝังมากับแอปอีกครั้ง ต้องเพิ่มเวอร์ชัน `OfflineMapStore.BUNDLED_FILE_NAME` เพื่อไม่ใช้ไฟล์เก่าจากการติดตั้งครั้งก่อน สคริปต์และ source ของ RMUTT รุ่นแรกยังเก็บไว้เพื่อทำซ้ำแผนที่เดิมได้ แต่ไม่ใช่แพ็กที่เลือกใช้ในแอปรุ่นนี้

## การใช้งาน

1. เปิดพิกัด SOS หรือพิกัดในแชต แพ็กทั้งสองจังหวัดถูกคัดลอกจาก APK ไป filesDir โดยไม่ต้องมีอินเทอร์เน็ต
2. เปิด GPS เพื่อแสดงตำแหน่งของคุณ ระยะตรงและ bearing จากทิศเหนือ ค่าทิศนี้ไม่ใช่ทิศที่โทรศัพท์กำลังหัน
3. “จัดการแผนที่” → “นำเข้าไฟล์” เพื่อเพิ่ม MBTiles แบบภาพจากผู้ให้บริการที่อนุญาตให้นำไปใช้ออฟไลน์ ไฟล์ไม่เกิน 512 MB
4. เลือกพื้นที่จากรายการ ใช้ “ดูพื้นที่แผนที่” เพื่อย้ายมุมมองไปยังขอบเขต หรือลบไฟล์นำเข้าที่ไม่ได้เลือกอยู่

รองรับ PNG/JPEG/WebP, TMS rows, tile 256/512, bounds ที่ไม่ข้ามเส้นวันที่ และ zoom 0–22 ยังไม่รองรับ vector/PBF, การดาวน์โหลดแพ็กจากบริการภายในแอป หรือการคำนวณเส้นทางถนน

metadata ต้องมี `format`, `bounds`; ควรมี `name`, `attribution` (ชื่อเจ้าของ/สัญญาอนุญาต) ฐานข้อมูลต้องมี `metadata(name,value)` และ `tiles(zoom_level,tile_column,tile_row,tile_data)` แนะนำให้มีดัชนีที่พิกัด tile และภาพครบทุกระดับซูมในพื้นที่ที่ประกาศ

## ตรวจสอบ

Build: `./gradlew.ps1 :app:assembleOfflineDebug :app:assembleOfflineDebugAndroidTest`

รัน `OfflineMapStoreTest` และ `LocationMapUiTest` บน Emulator ที่ปิด Wi-Fi/data เพื่อยืนยันว่าแผนที่จริง render จากไฟล์ ไม่ใช่แค่แสดงหมุดบนพื้นว่าง การทดสอบใช้พิกัดจำลอง ไม่เปลี่ยนข้อมูลบนโทรศัพท์จริงของผู้ใช้
