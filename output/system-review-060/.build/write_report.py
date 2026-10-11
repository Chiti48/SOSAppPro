import json
from pathlib import Path

ROOT = Path('C:/Users/gtsgr/SOSAppPro')
WORK = ROOT / 'output/system-review-060'
OUT = WORK / 'deliverables'
slides = json.loads((WORK / '.build/slides.json').read_text(encoding='utf-8'))
schema = json.loads((ROOT / 'app/schemas/com.sosapppro.data.SosDatabase/3.json').read_text(encoding='utf-8'))

def link(path, label=None):
    return f'[{label or path}]({(ROOT / path).as_posix()})'

parts = ['''# SOSAppPro — รีวิวระบบและสคริปต์นำเสนอภาษาไทย

จัดทำเสร็จ: 9 ตุลาคม 2026 • สถานะโค้ดและหลักฐานอ้างอิง: 8 ตุลาคม 2026 • แอป 0.6.0 (versionCode 7) • Room schema 3

เอกสารนี้ประกอบด้วยรีวิวปัจจุบัน สคริปต์พูดตามสไลด์ 18 หน้า ลำดับสาธิต และรายละเอียดฐานข้อมูล ใช้คู่กับ SOSAppPro_System_Schema_0.6.0.pptx ซึ่งมีบทพูดใน Speaker Notes ด้วย เวลานำเสนอโดยประมาณ 15–18 นาที ไม่รวมสาธิตจริง ทั้งนี้ปรับตามจังหวะพูดได้

## 1. ผลรีวิวภาพรวม

แอปทำงานแบบเก็บข้อมูลในเครื่องก่อน มีสามเส้นทางหลัก: SOS ที่ส่งต่อผ่านเครื่องใกล้ตัว, แชตข้อความส่วนตัวแบบ Nearby เชื่อมตรง และการซิงก์/แชต Cloud ผ่าน Firebase ผู้ใช้รายงานแล้วว่าการเชื่อมต่อสองเครื่อง การส่งข้อความออฟไลน์ และการเปลี่ยนบัญชี Google บนเครื่องเดิมทำงานได้

การรีวิวครั้งนี้อ่านโค้ดปัจจุบัน Schema และหลักฐานทดสอบเดิม ไม่ได้รันชุดทดสอบแอปใหม่หรือทดสอบ Cloud production ใหม่ จึงไม่ตีความผลของสองเครื่องว่าเป็นหลักฐานความทนทานภาคสนามทุกกรณี โค้ดปัจจุบันเป็นหลักเมื่อเอกสารแผนรุ่นเก่าระบุขอบเขตต่างกัน

| ระบบ | พฤติกรรมที่มีแล้ว | ขอบเขตที่ต้องอธิบาย |
|---|---|---|
| โปรไฟล์ | ชื่อ สถานะพร้อมช่วยเหลือ และปุ่ม saved/dirty | บันทึกแล้วหมายถึงเก็บในเครื่อง; สถานะผู้ช่วยเหลือระบุเอง |
| SOS | สร้าง ปิด ซ่อน แนบพิกัด รับและส่งต่อ revision | ปิดคำขอไม่ใช่หลักฐานว่าหน่วยงานรับเรื่องหรือช่วยเหลือสำเร็จ |
| Nearby | ค้นหาและยืนยันการเชื่อมต่อ ส่ง SOS และแชต | ต้องมี Bluetooth/Wi-Fi และสิทธิ์ที่เหมาะสม; ไม่ต้องมีอินเทอร์เน็ต |
| แชตออฟไลน์ | แตะ SOS เปิดห้องตาม originNodeId มีคิวและ ACK | ส่งตรงเฉพาะคู่สนทนาที่เชื่อมต่อ; ยังไม่มีไฟล์หรือแชตหลายทอด |
| Auth | Google sign-in/sign-out แยกพื้นที่ข้อมูลต่อบัญชี | ต้องปิด SOS ของบัญชีปัจจุบันก่อนเปลี่ยน; ประวัติเดิมอยู่บนเครื่องเดิม |
| Cloud SOS | ส่งโปรไฟล์/SOS พร้อม revision และการลองใหม่ | ไม่ใช่ระบบดึงประวัติ SOS ทั้งหมดกลับมาเมื่อเปลี่ยนโทรศัพท์ |
| Cloud chat | ห้องสองบัญชี รหัสเชิญ ข้อความ ไฟล์แนบ ค้นหาในเครื่อง | แยกจากห้อง Nearby; ไม่มี read receipt ข้ามเครื่องและไม่มี push เมื่อปิดแอป |
| ตั้งค่า | สถานะเครื่อง Nearby ตัวกรอง SOS คิว ทางลัดระบบ คู่มือ | การแสดงผลจำร่วมกันทุกบัญชี; ทางลัด Android ไม่ใช่การเพิ่ม backend แจ้งเตือน |

## 2. สถาปัตยกรรมที่ใช้อยู่จริง

MainActivity และ Compose UI เรียกบริการที่ AppGraph/LocalSession ประกอบขึ้นโดยตรง Room เป็นข้อมูลถาวรที่ UI สังเกตผ่าน Flow ส่วน SosRepository จัดการโปรไฟล์/SOS, NearbyRelay จัดการ transport ใกล้ตัว, DirectChatService จัดการแชตตรง และ ChatService จัดการ Cloud chat WorkManager เรียกงานซิงก์เมื่อเครือข่ายพร้อม

โครงสร้างนี้ยังไม่ใช่การแยกหน้าจอด้วย ViewModel/Hilt/Navigation Compose ตามแผนสถาปัตยกรรมบางฉบับ แม้มี dependency lifecycle-viewmodel-compose ก็ไม่ควรสรุปว่าใช้ MVVM ครบแล้ว

### เส้นทาง SOS

ผู้ใช้บันทึก → ลงลายเซ็น → transaction เก็บ messages + outbox → ส่ง Nearby ให้ peer ที่ยืนยันแล้ว → ผู้รับตรวจลายเซ็น/เวลา/revision → เก็บ Room → ตอบ ACK ข้อมูลที่ยังอยู่ใน TTL และมี hops เหลือสามารถส่งต่อได้ ปิดคำขอด้วย revision ใหม่และซ่อนด้วย tombstone เพื่อไม่ให้ข้อมูลเก่าทำให้คำขอกลับมาเปิด

### เส้นทางแชตออฟไลน์

แตะ SOS → อ่าน originNodeId → เปิด direct_rooms → บันทึก MESSAGE ลง direct_messages → ส่งเมื่อมี connection ที่พิสูจน์ nodeId ตรงผู้รับ → ผู้รับ commit Room → ACK ที่ผูกกับ digest ของข้อความ → ผู้ส่งตั้ง delivered การตรวจ Challenge/PROOF ทำระดับ connection และอาจสำเร็จก่อนผู้ใช้เปิดห้องแล้ว ลำดับในสไลด์แสดงเงื่อนไขการส่ง ไม่ได้บังคับให้ handshake เกิดหลังพิมพ์ข้อความทุกครั้ง

การเปิดห้องและเก็บคิวทำได้แม้ต้นทางยังไม่ได้เชื่อมตรงอยู่ในขณะนั้น แต่ข้อความจะรอจนเชื่อมถึงต้นทางโดยตรง SOS ที่รับผ่านเครื่องส่งต่อจึงไม่ได้ทำให้แชตส่งผ่านเครื่องส่งต่อโดยอัตโนมัติ

### บัญชีและข้อมูล

AccountWorkspaces เก็บ mapping จาก hash ของ Firebase UID ไป workspace ID ใน SharedPreferences แต่ละ workspace มีไฟล์ Room และ Keystore alias ของตนเอง บัญชีที่กลับเข้าใช้จะเปิดพื้นที่เดิม ส่วนบัญชีใหม่สามารถรับช่วงข้อมูล guest ตามเงื่อนไขในโค้ด เมื่อรับช่วงแล้วระบบสร้างพื้นที่ guest ใหม่ ฐานข้อมูล legacy sosapp.db ยังเก็บไว้และมี migration 1→2→3

เมื่อเปลี่ยนบัญชี AppGraph หยุด Nearby/listener/session เก่าและเปิด session ใหม่ กุญแจของแต่ละบัญชีทำให้ตัวตน nodeId เปลี่ยนไปตาม workspace การล้างข้อมูลแอป ถอนติดตั้ง หรือย้ายโทรศัพท์จึงไม่เท่ากับการสลับบัญชีบนเครื่องเดิม และยังไม่มีการกู้ประวัติ SOS/แชตออฟไลน์ครบชุดจาก Cloud

## 3. API และ SDK ปัจจุบัน

ตารางนี้อ้างอิง dependency และการเรียกใช้ใน workspace ไม่ใช่คำแนะนำให้อัปเกรดไปเวอร์ชันล่าสุด

| API / SDK | รุ่นที่ประกาศใน build | การใช้งาน |
|---|---|---|
| Android / Kotlin / Jetpack Compose Material 3 | minSdk 26, target/compileSdk 36; Compose BOM 2025.02.00 | UI, lifecycle และสิทธิ์ระบบ |
| Room / SQLite | 2.8.5 | ฐานข้อมูลถาวรต่อ workspace, transaction, Flow และ migration |
| WorkManager | 2.10.1 | durable queue และ retry งาน Cloud เมื่อมีเครือข่าย |
| Nearby Connections | play-services-nearby 19.3.0 | discovery, P2P_CLUSTER, connection และ byte payload |
| Credential Manager / Google ID | 1.5.0 / 1.1.1 | เลือก Google และล้าง credential state เมื่อออกจากบัญชี |
| Firebase Auth / Firestore / Storage | Firebase BOM 34.19.0 | UID, เอกสารและ listener, transaction, ไฟล์แนบ |
| Coroutines / Serialization | 1.10.2 / 1.8.1 | งาน asynchronous และ JSON protocol |
| LocationManager / GNSS | Android API | พิกัดจากอุปกรณ์ ไม่พบ Maps/geocoding API ในเส้นทางนี้ |
| Android Keystore / Java crypto | Android API | EC P-256, SHA256withECDSA และ SHA-256 fingerprint |

ไม่มี REST API, Cloud Functions หรือบริการ push ของแอปเองในโค้ดที่ตรวจ Firestore ใช้ memory cache ของ SDK ขณะที่ Room เป็นชั้นเก็บข้อมูลถาวรของแอป

## 4. ข้อเสนอแก้ไขตามลำดับความสำคัญ

### ลำดับ 1 — พื้นที่เต็มทำให้รับข้อมูลใหม่ไม่ได้

เมื่อ messages รวมถึง 5,000 แถว SosRepository.receive ปฏิเสธ SOS ใหม่ที่ยังไม่มีในฐานข้อมูล ส่วนการอัปเดตแถวเดิมยังผ่านเงื่อนไขนี้ได้ ขีดจำกัดไม่ได้ครอบการสร้าง SOS ของเจ้าของทุกเส้นทาง สำหรับ direct_messages จำกัด 10,000 แถวทั้งส่งและรับ โดยนับประวัติเดิมด้วย การซ่อน SOS เก็บ tombstone จึงไม่ได้คืนพื้นที่แถว และไม่พบงาน cleanup อัตโนมัติที่นำ helper ไปใช้งาน

**ผลกระทบ:** เครื่องที่ใช้นานอาจหยุดรับคำขอหรือส่ง/รับแชต แม้การเชื่อมต่อยังปกติ

**ข้อเสนอ:** เพิ่มตัวเลขพื้นที่และคำอธิบายในตั้งค่า กำหนด retention และการล้างที่รักษา tombstone/หลักฐาน dedup ตามช่วงที่ protocol ต้องใช้ แยกประวัติจากคิวรอส่ง พร้อมทดสอบขอบเขต 4,999/5,000 และ 9,999/10,000 แถว รวมถึงการรับ revision เก่าหลัง cleanup

### ลำดับ 2 — การเปลี่ยนบัญชีอาจรอ Cloud นาน

ChatService.flush ถือ cloud.accountGate ครอบการส่ง pending ทั้ง batch แม้มี timeout 90 วินาทีต่อข้อความ ส่วน createRoom/joinRoom/loadOlder/download บางเส้นทางรอ network โดยไม่มี timeout เฉพาะ ขณะที่การเปลี่ยนบัญชีต้องใช้ gate เดียวกัน

**ผลกระทบที่คาดจากโค้ด:** การสลับบัญชีอาจช้าขณะคิวกำลังส่งหรือเครือข่ายติดขัด ยังไม่ได้วัดอาการด้วย load test ในรอบนี้ และไม่ควรนำ 50 × 90 วินาทีไปอ้างเป็นเวลารอจริง เพราะ retry บางกรณีออกจาก loop ก่อน

**ข้อเสนอ:** ลดช่วง critical section ให้ตรวจและตรึง session/UID อย่างปลอดภัย กำหนด timeout/cancellation ให้ครบทุก network operation และทดสอบ sign-out ระหว่าง upload, reconnect และ auth เปลี่ยน เพื่อไม่ให้การลด lock ทำให้ข้อมูลข้ามบัญชี

### ลำดับ 3 — การแจ้งเตือนและการดูแลข้อมูล

ปัจจุบันมี badge/in-app unread และ notification ของ foreground service แต่ยังไม่มี push สำหรับข้อความใหม่ขณะปิดแอป ควรออกแบบแจ้งเตือน Cloud และพฤติกรรม Nearby ให้เข้ากับ lifecycle พร้อมระบุความหมายสถานะส่งให้ตรงหลักฐาน เพิ่มนโยบาย retention/cache และการส่งออกหรือกู้ข้อมูลที่ผู้ใช้เลือกได้ก่อนทำฟีเจอร์ลบประวัติ

### ลำดับ 4 — ความพร้อมก่อนขยายกลุ่มใช้งาน

APK ที่ส่งมอบล่าสุดเป็น debug build ควรเตรียม release signing และการติดตาม crash/performance รวมถึงทดสอบหลายเครื่อง เครือข่ายขาดช่วง ระยะทาง การปิดจอ แบตเตอรี่หลายชั่วโมง และการส่งไฟล์ระหว่าง Google สองบัญชีจริง การทดสอบนี้ต้องแยกหลักฐานจาก Emulator หรือการเข้าถึง bucket ด้วยสิทธิ์ IAM

### ลำดับ 5 — ดูแลโค้ดและเอกสารให้สอดคล้อง

แยกการจัดการ state ของแต่ละหน้าจอออกจาก MainActivity ตามความจำเป็น รักษา AppGraph/session boundary ที่ใช้แยกบัญชี และปรับเอกสารแผนให้ระบุสิ่งที่มีจริงเทียบกับ roadmap ไม่ควรเพิ่ม dependency เพื่อให้ตรงชื่อสถาปัตยกรรมเพียงอย่างเดียว

## 5. ความหมายของสถานะและขอบเขตความเชื่อถือ

| คำหรือค่า | ความหมาย |
|---|---|
| บันทึกโปรไฟล์แล้ว | ข้อมูลตรงกับที่บันทึกใน Room ไม่ได้ยืนยัน Cloud ซิงก์เสร็จ |
| SOS Pending | บันทึกในเครื่องแล้ว ยังไม่มี ACK ที่เพียงพอสำหรับ revision ปัจจุบัน |
| SOS Sent | peer ยืนยันการเก็บ revision นั้น ไม่ใช่เจ้าหน้าที่รับเรื่อง |
| SOS Synced | Cloud ยืนยัน revision |
| direct delivered | ACK จากคู่สนทนาตาม digest หลังเก็บข้อความ |
| Cloud chat SYNCED | เซิร์ฟเวอร์เก็บเอกสารและยืนยัน serverAt |
| seen | สถานะเปิดอ่านเฉพาะเครื่องนี้ ไม่มี read receipt ส่งให้คู่สนทนา |
| ลายเซ็น / nodeId | พิสูจน์ความสอดคล้องกับกุญแจ ไม่ยืนยันชื่อจริงหรืออาชีพ |
| rescuer | ผู้ใช้ระบุความพร้อมช่วยเหลือเอง |

SOS และพิกัดที่แนบมีไว้เผยแพร่ต่อ peer ที่เกี่ยวข้อง แชตตรงใช้ Nearby connection และ packet ที่ลงลายเซ็น ส่วน Cloud ใช้ Auth และ member rules ยังไม่ได้เป็นระบบ E2EE ของ Cloud chat และไม่มีแชตหลายทอดแบบ E2EE การรีวิวนี้ไม่ได้เป็น penetration test หรือการรับรองจากผู้ตรวจภายนอก

## 6. หลักฐานการทดสอบที่ใช้อ้างอิง

| หลักฐาน | สิ่งที่ยืนยันได้ | ขอบเขต |
|---|---|---|
| ผู้ใช้รายงานในบทสนทนา | สองเครื่องเชื่อมต่อและส่งแชตออฟไลน์ได้; สลับ Google บนเครื่องเดิมได้ | ไม่มี log ภาคสนามใหม่ที่วัดทุกเงื่อนไข |
| Auth 0.5.0 RESULTS | Android tests 13 กรณี และ JVM tests 5 กรณีผ่าน | ผลของรอบนั้น |
| UX/settings 0.6.0 RESULTS | UI tests 5 กรณีผ่าน; layout สองกรณีรันซ้ำเพื่อเก็บภาพ; lint 0 errors/29 warnings | ไม่บวก layout ที่ซ้ำเป็น test ใหม่ |
| เอกสาร Cloud/Storage | มีการตั้ง Storage และทดสอบ upload/download/compare/delete ด้วย CLI/IAM | แยกจาก member rules Emulator และการส่งไฟล์จริงระหว่างสองผู้ใช้ |

ภาพหน้าจอในสไลด์นำจากชุด verification โดยใช้ข้อมูลจำลอง ไม่ใช่ข้อมูลคำขอฉุกเฉินจริง รอบนี้ตรวจเอกสารและงานนำเสนอ ไม่ได้รันทดสอบแอปซ้ำ

## 7. สคริปต์พูดตามสไลด์

ใช้ข้อความต่อไปนี้เป็นบทพูด ตั้งแต่เปิดเรื่องไปจนถึงสรุปงานถัดไป สามารถเปลี่ยนคำลงท้ายตามผู้บรรยาย
''']

for i, slide in enumerate(slides, 1):
    parts.append(f"\n### สไลด์ {i:02d} — {slide['title'].replace(chr(10), ' ')}\n\n{slide['notes']}\n\nแหล่งตรวจสอบ: " + ' · '.join(link(s, Path(s).name) for s in slide['sources']) + '\n')

parts.append('''
## 8. สคริปต์สาธิตสองเครื่อง

เตรียมเครื่อง A และ B รุ่นแอปเดียวกัน อนุญาตสิทธิ์ เปิด Bluetooth/Wi-Fi และปิดอินเทอร์เน็ตให้เห็นชัด เตรียมข้อมูลตัวอย่างและไม่ใช้ข้อความฉุกเฉินจริง หากสาธิต Google sign-in ให้เปิดอินเทอร์เน็ตในช่วงนั้น

| ขั้น | การกระทำ | บทพูดและสิ่งที่ควรเห็น |
|---|---|---|
| 1 | เปิดเครือข่ายใกล้ตัวและยืนยันรหัสทั้งสองฝั่ง | “ทั้งสองเครื่องเชื่อมกันผ่าน Nearby โดยไม่ได้ใช้อินเทอร์เน็ต” |
| 2 | เครื่อง A บันทึก SOS ตัวอย่าง | “ข้อมูลเก็บในเครื่องก่อน เมื่อเครื่อง B รับแล้วจึงมี ACK” ตรวจชื่อ ข้อความ และสถานะ |
| 3 | เครื่อง B แตะ SOS ที่ได้รับ | “เราเริ่มแชตจากต้นทางคำขอนี้ได้ทันที” ตรวจเปิดห้องถูก nodeId |
| 4 | ส่งข้อความไปกลับ | “ส่งถึงหมายถึงอีกเครื่องเก็บข้อความแล้ว ยังไม่ได้เป็น read receipt” |
| 5 | เครื่อง A ปิด SOS | เครื่อง B ต้องเห็นปิดคำขอแล้วพร้อมกากบาทหลังรับ revision ใหม่ |
| 6 | แก้ชื่อหรือสถานะพร้อมช่วยเหลือ | ปุ่มเปลี่ยนเป็นเขียว กดบันทึกแล้วกลับสีเทาพร้อมข้อความบันทึกแล้ว |
| 7 | เปิดอินเทอร์เน็ต สลับบัญชี A → B → A | ปิด SOS ก่อนสลับ ตรวจข้อมูลแยก และประวัติ A กลับมา |
| 8 | เปิดตั้งค่าและเปลี่ยนตัวกรอง | กลับหน้าภาพรวม/เปิดหน้าจอใหม่เพื่อดูค่าที่จำไว้ |

หากต้องการสาธิตคิว ให้ปิด Nearby ชั่วคราว ส่งข้อความตัวอย่างให้เห็นรอส่ง แล้วเชื่อมกลับเพื่อดูการลองส่งและไม่มีข้อความซ้ำ แยกการทดสอบ Cloud file ไว้อีกช่วง โดยตรวจสมาชิกห้อง ไฟล์ที่รับ และบัญชีที่ไม่มีสิทธิ์

## 9. ภาคผนวก: Room schema 3 ครบทุกตาราง

ชนิดข้อมูลด้านล่างเป็น SQLite affinity ตาม exported schema; Boolean ใน Kotlin เก็บเป็น INTEGER ตารางทั้งหมดไม่มี foreign key constraint ที่ประกาศใน Room ความสัมพันธ์ในสไลด์จึงเป็นความสัมพันธ์ที่ application code ดูแล ไม่ใช่การรับรอง referential integrity โดยฐานข้อมูล
''')

for e in schema['database']['entities']:
    pk=e['primaryKey']['columnNames']
    parts.append(f"\n### `{e['tableName']}`\n\nPrimary key: " + ' + '.join(f'`{k}`' for k in pk) + '\n\n| Field | SQLite | NULL ได้ | Key |\n|---|---|---|---|\n')
    for f in e['fields']:
        parts.append(f"| `{f['columnName']}` | {f['affinity']} | {'ไม่ได้' if f.get('notNull') else 'ได้'} | {'PK' if f['columnName'] in pk else '—'} |\n")
    indexes=e.get('indices',[])
    parts.append('\nIndex เพิ่มเติม: ' + ('; '.join(', '.join(i['columnNames']) for i in indexes) if indexes else 'ไม่มีนอกเหนือจาก primary key') + '\n')

parts.append('''
### ความสัมพันธ์ที่โค้ดดูแล

- `users` มีหนึ่งโปรไฟล์ใน workspace (`slot = 1`); `messages.mine` แยกคำขอเจ้าของกับที่รับมา
- `outbox.type = USER` ใช้ entityId อ้าง localUuid; `MESSAGE` อ้าง message id พร้อม revision
- `peer_receipts.messageId` เชื่อมกับ messages พร้อม revision และ peerId
- `chat_messages.accountUid + roomId` เชื่อมกับ `chat_rooms.accountUid + id`
- `direct_messages.peerNodeId` เชื่อมกับ `direct_rooms.nodeId`
- `chat_messages` และ `direct_messages` เก็บ state ของคิวในแถวข้อความเอง

Migration 1→2 เพิ่ม Cloud chat; 2→3 เพิ่ม direct chat โดยรักษาข้อมูลเดิม ไม่มี fallbackToDestructiveMigration ในตัวเปิดฐานข้อมูลที่ตรวจ

## 10. ภาคผนวก: Cloud schema และข้อจำกัด protocol

| Path | Fields ที่ใช้งาน |
|---|---|
| `users/{uid}/devices/{localUuid}` | ownerUid, localUuid, nodeId, displayName, rescuer, deleted, revision, createdAt, updatedAt, serverUpdatedAt |
| `users/{uid}/devices/{localUuid}/messages/{id}` | id, localUuid, ownerUid, nodeId, payload, revision, active, deleted, createdAt, updatedAt, serverUpdatedAt |
| `conversations/{roomId}` | ownerUid, memberUids, title, createdAt |
| `conversations/{roomId}/messages/{messageId}` | senderUid, senderName, text, createdAt, serverAt, fileName, mime, bytes, storagePath |
| Storage `chat/{roomId}/{senderUid}/{messageId}` | binary object พร้อม metadata MIME/size |

`users/{uid}` ในแผนผังแสดงตำแหน่ง parent path ไม่ได้หมายความว่ามี schema เอกสารผู้ใช้ระดับนั้นครบชุด ห้อง Cloud มีสมาชิกสูงสุดสอง UID ข้อความและไฟล์ที่ส่งแล้วใช้กติกา immutable/idempotent ตาม rules และโค้ดส่งซ้ำ

| ข้อจำกัด | ค่าปัจจุบัน |
|---|---|
| ชื่อที่แสดง | ไม่เกิน 40 ตัวอักษรตาม String.length |
| SOS text | ไม่เกิน 240 ตัวอักษรตาม String.length |
| SOS TTL | สูงสุด 24 ชั่วโมง; เริ่มต้น 8 hops |
| เวลาต้นทาง | receive ยอมเวลาล่วงหน้าไม่เกิน 10 นาที และต้องยังไม่หมดอายุ |
| revision | 1 ถึง 1,000,000; รับอัปเดตตามกติกา monotonic |
| Direct / Cloud text | ไม่เกิน 2,000 ตัวอักษรตาม String.length |
| Direct packet | CHAT_V1, PROOF / MESSAGE / ACK, protocol 1 |
| ไฟล์ Cloud | JPG / PNG / WebP / PDF / TXT ไม่เกิน 10,485,760 bytes (10 MiB; UI ใช้คำว่า 10 MB) |
| Cloud history | listener ล่าสุด 100 ข้อความต่อห้อง และโหลดก่อนหน้าเป็นหน้าได้ |
| การค้นหา | ค้นจากข้อมูลที่โหลดเก็บในเครื่องแล้ว |
| GPS | ใช้พิกัดล่าสุดอายุไม่เกิน 5 นาที หรือรอ fresh fix สูงสุดประมาณ 15 วินาที |

ค่า String.length ของ Kotlin นับหน่วย UTF-16 จึงอาจไม่ตรงจำนวนอักขระที่ผู้ใช้มองเห็น โดยเฉพาะ emoji บางชนิด

## 11. แหล่งอ้างอิงหลักและสถานะเอกสาร

แผน PROJECT_PLAN_TH.md ใช้อ่านเจตนารมณ์และ roadmap แต่ข้อสรุปสภาพปัจจุบันยึด implementation เป็นหลัก เอกสาร CHAT_INTEGRATIONS_TH.md มีทั้งข้อความประวัติรุ่น 0.3.1 และอัปเดต Storage วันที่ 8 ตุลาคม 2026 ข้อความเก่าว่าไม่มี Nearby chat จึงไม่ใช่สถานะของ 0.6.0

ตำแหน่งอ้างอิงต่อไปนี้เป็นไฟล์ใน workspace ที่ใช้รีวิว และอาจเปลี่ยนตามการพัฒนารอบถัดไป:
''')
refs=sorted(set(s for slide in slides for s in slide['sources']) | {
    'app/src/main/java/com/sosapppro/data/AccountWorkspaces.kt',
    'app/schemas/com.sosapppro.data.SosDatabase/3.json',
    'docs/PROJECT_PLAN_TH.md', 'firebase.json',
})
for ref in refs:
    if not (ROOT/ref).exists():
        raise FileNotFoundError(ref)
    parts.append('- '+link(ref)+'\n')
OUT.mkdir(exist_ok=True)
(OUT/'SOSAppPro_Review_and_Presenter_Script_TH.md').write_text(''.join(parts),encoding='utf-8')
print('Written report with',len(slides),'slide scripts and',len(schema['database']['entities']),'tables')
