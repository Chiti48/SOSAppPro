# บทพูดและคำอธิบายโค้ด SOSAppPro

เวลาแนะนำ 12–15 นาที ใช้คู่กับ PowerPoint 18 สไลด์

## สไลด์ 1: SOSAppPro

เปิดการนำเสนอ: SOSAppPro เป็นแอป Android ต้นแบบสำหรับบันทึกคำขอความช่วยเหลือ สื่อสารกับเครื่องใกล้เคียง และซิงก์ข้อมูลเมื่อมีอินเทอร์เน็ต จุดสำคัญคือข้อมูลเริ่มที่เครื่องผู้ใช้ก่อน การส่งต่อกับการซิงก์เป็นงานคนละส่วน วันนี้จะอธิบายโค้ดหลักและเครื่องมือที่ใช้ ใช้เวลาประมาณ 12–15 นาที ภาพหน้าจอเป็นภาพจากการตรวจแอปที่เก็บไว้ในโปรเจกต์ ไม่ใช่ภาพการทดสอบสดในวันนำเสนอ

ไฟล์อ้างอิง:
- app/build.gradle.kts
- output/verification/settings-theme/ui-review/01-home.png

## สไลด์ 2: ความสามารถหลักของแอป

เริ่มจากการใช้งานจริง ผู้ใช้ส่ง SOS ด่วนหรือกรอกข้อความได้ หากยังไม่มีพิกัด แอปยังบันทึกคำขอได้ แล้วอัปเดตพิกัดภายหลังเมื่อได้รับข้อมูลที่เหมาะสม มีแชตทั้ง Cloud และ Nearby มีศูนย์กู้ภัยสำหรับจัดการเคสและมีแผนที่ออฟไลน์ที่อ่านไฟล์แผนที่ในเครื่อง ทั้งหมดเป็นความสามารถของต้นแบบ ไม่ใช่ระบบเชื่อมศูนย์รับแจ้งเหตุอย่างเป็นทางการ

ไฟล์อ้างอิง:
- app/src/main/java/com/sosapppro/MainActivity.kt
- app/src/main/java/com/sosapppro/ui/SosAppScreen.kt
- app/src/main/java/com/sosapppro/location/OfflineMapStore.kt
- output/verification/settings-theme/ui-review/02-sos.png

## สไลด์ 3: เครื่องมือพัฒนาและสร้าง APK

แยกเครื่องมือพัฒนาออกจากไลบรารีในแอป ภาษาแอปคือ Kotlin ส่วน Cloud Functions เป็น JavaScript บน Node.js 22 โปรเจกต์ใช้ Gradle Wrapper 8.13, Android Gradle Plugin 8.13.2 และ Kotlin plugin 2.2.10 README ระบุ Android Studio สำหรับตั้งค่า SDK แต่ build ที่ตรวจได้ในแชตใช้ PowerShell กับ Gradle มี Android SDK และ ADB สำหรับติดตั้ง APK และตรวจเครื่อง JDK บนเครื่องที่รันทดสอบเป็น 21 ส่วน compileOptions และ jvmTarget ตั้งเป็น 17 ใช้ Codex ช่วยตรวจโค้ด รันทดสอบและจัดเอกสารในงานนี้ Git ใช้จัดการเวอร์ชันของโค้ด ไม่ใช่ส่วนประกอบ runtime ของแอป

ไฟล์อ้างอิง:
- build.gradle.kts
- gradle/wrapper/gradle-wrapper.properties
- gradlew.ps1
- README.md
- functions/package.json
- app/build.gradle.kts

## สไลด์ 4: ไลบรารีและบริการที่แอปใช้

Jetpack Compose และ Material 3 สร้างหน้าจอแบบ declarative ส่วน Room 2.8.5 จัดเก็บข้อมูล SQLite ในเครื่อง Coroutines และ Flow รองรับงานเบื้องหลังกับการเปลี่ยนแปลงข้อมูล WorkManager 2.10.1 จัดคิวซิงก์ที่ต้องมีเน็ต Nearby Connections 19.3.0 เป็นช่องทางสื่อสารกับอุปกรณ์ใกล้เคียง MapLibre 13.7.1 ใช้แสดงแผนที่ Firebase Auth จัดการบัญชี Firestore เก็บข้อมูล Cloud Storage เก็บไฟล์ และ FCM ใช้ส่ง push notification Cloud Functions อยู่ฝั่งเซิร์ฟเวอร์ ไม่ได้ทำงานอยู่ใน APK

ไฟล์อ้างอิง:
- app/build.gradle.kts
- functions/package.json

## สไลด์ 5: โครงสร้างโค้ดและหน้าที่

หน้าจอใน MainActivity กับ ui เรียก repository เพื่อเปลี่ยนข้อมูล AppGraph และ LocalSession ใน SOSApplication สร้างและเชื่อม dependencies ด้วยตนเอง ไม่พบความจำเป็นต้องอ้างว่าโปรเจกต์ใช้ Hilt หรือ MVVM เต็มรูปแบบ repository ควบคุมกฎและ transaction, domain กำหนดรูปแบบและการตรวจ SOS, Room เก็บข้อมูล ส่วน relay กับ cloud จัดการส่งต่อและซิงก์คนละช่องทาง เมื่อ Room เปลี่ยนค่า Flow จะส่งข้อมูลกลับให้ Compose

ไฟล์อ้างอิง:
- app/src/main/java/com/sosapppro/MainActivity.kt
- app/src/main/java/com/sosapppro/SOSApplication.kt
- app/src/main/java/com/sosapppro/data/SosRepository.kt
- app/src/main/java/com/sosapppro/data/Database.kt

## สไลด์ 6: หน้าจอเปลี่ยนตามข้อมูลด้วย Flow

อธิบายโค้ดทีละส่วน messages คือ Flow จาก DAO ที่ repository เปิดให้หน้าจอใช้ collectAsState แปลงค่าที่ไหลเข้ามาเป็น Compose State โดยเริ่มจากรายการว่าง เมื่อบันทึกหรือรับ SOS ใหม่ Room ส่งค่าล่าสุดและ Compose ปรับหน้าจอ ไม่ต้องดึงข้อมูลใหม่ทุกครั้งด้วยปุ่ม refresh ส่วนงานฐานข้อมูลและเครือข่ายทำผ่าน coroutine โค้ดบนสไลด์คัดบางส่วนและจัดบรรทัดเพื่อให้อ่านง่าย

ไฟล์อ้างอิง:
- app/src/main/java/com/sosapppro/MainActivity.kt
- app/src/main/java/com/sosapppro/data/SosRepository.kt
- app/src/main/java/com/sosapppro/data/Database.kt

## สไลด์ 7: แบบจำลองข้อมูล SOS

หนึ่ง SOS มี id ที่คงเดิมเพื่อระบุเหตุการณ์ originNodeId คือ fingerprint ของกุญแจสาธารณะของต้นทาง localUuid เป็นตัวระบุโปรไฟล์อุปกรณ์ revision เพิ่มทุกครั้งที่เปลี่ยนข้อมูลเพื่อแยกฉบับใหม่เก่า ส่วน active, deleted และ expiresAt มีหน้าที่ต่างกัน deleted เป็น tombstone เพื่อไม่ให้ข้อความที่ซ่อนไปแล้วกลับมาจากการส่งต่อ มี payload เก็บ SignedSos, peerAckRevision และ cloudAckRevision แยกหลักฐานการรับของ peer กับ Cloud และ OutboxEntity เก็บ revision ที่ต้องอัปโหลด

ไฟล์อ้างอิง:
- app/src/main/java/com/sosapppro/domain/Protocol.kt
- app/src/main/java/com/sosapppro/data/Database.kt

## สไลด์ 8: บันทึก SOS และคิวซิงก์พร้อมกัน

saveSos ทำงานภายใน db.withTransaction และเรียก saveOwned โค้ดบนสไลด์เป็น saveOwned ที่คัดและจัดบรรทัดใหม่ signer.sign สร้างข้อมูลที่ลงลายเซ็น entity แปลงเป็นแถวฐานข้อมูล จากนั้น insert หรือ update และ enqueue งาน Cloud ใน transaction เดียวกัน ถ้าฐานข้อมูลล้มเหลวระหว่างทาง transaction จะไม่เหลือข้อมูลเพียงครึ่งเดียว จุดนี้ช่วยป้องกันมี SOS แต่ไม่มีงานซิงก์ ข้อมูลถูกเก็บก่อนรออินเทอร์เน็ต แต่การบันทึกสำเร็จยังไม่เท่ากับผู้รับได้รับแล้ว

ไฟล์อ้างอิง:
- app/src/main/java/com/sosapppro/data/SosRepository.kt

## สไลด์ 9: รับเฉพาะฉบับใหม่จากต้นทางเดิม

acceptsUpdate ใช้ revision เปรียบเทียบฉบับข้อมูลแทนการใช้เวลาของแต่ละเครื่อง ต้องเป็น originNodeId, localUuid และ createdAt เดิม ฉบับใหม่ต้องมี revision มากกว่า ข้อมูลที่ deleted แล้วต้องคง deleted และข้อมูลที่ปิด active แล้วเปิดกลับไม่ได้ผ่านการอัปเดตจาก peer ก่อนถึงกฎนี้ receive เรียก signed.verify เพื่อตรวจข้อมูล ลายเซ็น ECDSA และ fingerprint ของ public key การลงลายเซ็นช่วยตรวจการแก้ไขข้อมูล แต่ไม่ได้ยืนยันตัวตนทางราชการและไม่ได้เข้ารหัสข้อความ SOS

ไฟล์อ้างอิง:
- app/src/main/java/com/sosapppro/domain/Protocol.kt
- app/src/main/java/com/sosapppro/data/SosRepository.kt
- app/src/main/java/com/sosapppro/data/DeviceIdentity.kt

## สไลด์ 10: Nearby ยืนยันหลังบันทึกลงเครื่อง

NearbyRelay รับ packet แล้วเรียก repo.receive ซึ่งตรวจลายเซ็น อายุข้อมูล hops และกฎ revision จากนั้นบันทึก Room ให้เสร็จ จึงส่ง ACK กลับไปพร้อม messageId, revision และ digest เพื่อระบุข้อมูลฉบับที่รับจริง การส่ง payload สำเร็จในวิทยุเพียงอย่างเดียวไม่เพียงพอที่จะนับว่าบันทึกแล้ว หลังรับข้อมูลจะ requestSosFlush เพื่อพยายามส่งต่อ ส่วน hops ลดลงทุกครั้งและเริ่มที่ MAX_HOPS 8 แอปจัดการหลายทอดเอง Nearby ไม่ได้ให้ multi-hop โดยอัตโนมัติ

ไฟล์อ้างอิง:
- app/src/main/java/com/sosapppro/relay/NearbyRelay.kt
- app/src/main/java/com/sosapppro/data/SosRepository.kt
- app/src/main/java/com/sosapppro/domain/Protocol.kt

## สไลด์ 11: Cloud Sync ทำงานเมื่อเครือข่ายพร้อม

WorkManager ได้ constraints ว่าต้องมีเครือข่าย connected และตั้ง exponential backoff เริ่มหนึ่งนาที Worker อ่าน Outbox แล้วเช็กว่า revision ยังเป็นฉบับล่าสุดก่อน upload อัปโหลดสำเร็จจึงเรียก cloudAck เพื่อลบงานที่ตรง revision ถ้าเครือข่ายล้มเหลวให้ Result.retry แต่ข้อผิดพลาดสิทธิ์หรือข้อมูลไม่ถูกต้องจะถูก BLOCKED เพื่อให้แก้สาเหตุ ไม่วน retry ไปเรื่อย หากยังไม่ล็อกอินหรือไม่มี Cloud config จะรอไว้ โค้ดบนสไลด์เป็นช่วงอัปโหลดภายใน try ของ Worker

ไฟล์อ้างอิง:
- app/src/main/java/com/sosapppro/cloud/CloudSyncWorker.kt
- app/src/main/java/com/sosapppro/cloud/CloudBackend.kt
- app/src/main/java/com/sosapppro/data/SosRepository.kt

## สไลด์ 12: สถานะ SOS แยกจากการเชื่อมต่อ

อ่าน when จากบนลงล่าง ถ้าปิดหรือ deleted ให้ CLOSED ก่อน ถ้า expiresAt น้อยกว่าหรือเท่ากับตอนนี้ให้ EXPIRED แม้ยังเชื่อมต่ออยู่ ถ้าเป็นคำขอคนอื่นและไม่พบต้นทางใน connectedNodeIds ให้ UNCONFIRMED ส่วนกรณีที่เหลือ ACTIVE ดังนั้นการหลุดสัญญาณไม่ควรไปแก้ active ของคำขอที่คนอื่นลงลายเซ็นไว้ และคำขอของเราเองยังเปิดอยู่ขณะออฟไลน์ได้ โค้ดนี้มี unit test ตรวจขอบเขตเวลาหมดอายุพอดีด้วย

ไฟล์อ้างอิง:
- app/src/main/java/com/sosapppro/ui/SosStatus.kt
- app/src/test/java/com/sosapppro/ui/SosStatusTest.kt

## สไลด์ 13: ตำแหน่งสดและแผนที่ออฟไลน์

GpsFix ใช้พิกัดพร้อม accuracy และ capturedAt การแชร์ตำแหน่งในแชตมี LocationPoint ที่ตรวจละติจูด ลองจิจูด session และ sequence โดย stale มองพิกัดเกิน 90 วินาทีหรืออยู่อนาคตเกิน 30 วินาทีเป็นข้อมูลเก่า collapseLocations ใช้เจ้าของและ session แยกกลุ่ม แล้วเลือก sequence ใหม่สุด จึงไม่ให้แพ็กเก็ตเก่าทำให้การแชร์ที่หยุดแล้วกลับมา ส่วน OfflineMapStore ติดตั้งแพ็ก MBTiles ที่มากับแอปและนำเข้าเพิ่มได้ MapLibre แสดงแผนที่ได้เฉพาะข้อมูลพื้นที่และระดับซูมที่มีในแพ็ก ภาพเป็นหลักฐานตัวอย่างแผนที่จากโปรเจกต์

ไฟล์อ้างอิง:
- app/src/main/java/com/sosapppro/data/GpsFix.kt
- app/src/main/java/com/sosapppro/location/LocationPoint.kt
- app/src/main/java/com/sosapppro/location/OfflineMapStore.kt
- app/src/main/java/com/sosapppro/location/LocationMapActivity.kt
- output/verification/offline-map-native.png

## สไลด์ 14: แชต บัญชี และการแจ้งเตือน

ChatService เป็นแชตผ่าน Cloud ส่วน DirectChatService และ MeshChatService ดูแล Nearby และการส่งต่อซองข้อมูลหลายทอด parseChatInvite รับ UUID เดียวจากข้อความเชิญและปฏิเสธข้อความกำกวม MeshProtocol ใช้ AES-GCM เข้ารหัสเนื้อหาซองและเข้ารหัสกุญแจสำหรับผู้รับ อย่าสรุปว่าทุกช่องทางแชตเป็น end-to-end เหมือนกัน LocalSession แยกฐานข้อมูล กุญแจและไฟล์ตาม workspace ของบัญชี และ requireSwitchAllowed บังคับหยุดแชร์ตำแหน่งกับปิด SOS ก่อนเปลี่ยนบัญชี Cloud Functions ฟังการเปลี่ยนแปลง Firestore แล้วเรียก FCM สำหรับ push ส่วน Android ใช้ PushMessagingService และการแจ้งเตือนภายในเครื่อง

ไฟล์อ้างอิง:
- app/src/main/java/com/sosapppro/chat/ChatService.kt
- app/src/main/java/com/sosapppro/chat/MeshChatService.kt
- app/src/main/java/com/sosapppro/chat/MeshProtocol.kt
- app/src/main/java/com/sosapppro/chat/ChatInvites.kt
- app/src/main/java/com/sosapppro/SOSApplication.kt
- functions/index.js
- app/src/main/java/com/sosapppro/push/PushMessagingService.kt
- firestore.rules

## สไลด์ 15: ผล Unit Test ของโปรเจกต์

ผลนี้อ้างอิงรอบที่รันจริงวันที่ 26 ตุลาคม 2026 ซึ่งมี 20 tests ผ่านครบ ไม่ใช่การรันใหม่วันที่สร้างสไลด์ แบ่งเป็น ConnectionRecovery 3, ChatInvites 2, LocationPoint 2, Protocol 5, RescueModels 3 และ SosStatus 5 หนึ่งเมธอด @Test นับหนึ่งเคส แม้มีหลาย assertions หรือ loop ภายใน ผล unit test พิสูจน์ logic ที่ถูกตรวจเท่านั้น ไม่ใช่หลักฐานว่า Bluetooth หรือการแจ้งเตือนทำงานได้ทุกสภาพแวดล้อม

ไฟล์อ้างอิง:
- output/unit-test-submission-2026-10-26/test-case-output.txt
- output/unit-test-submission-2026-10-26/gradle-output.txt
- app/src/test/java/com/sosapppro/ui/SosStatusTest.kt

## สไลด์ 16: ตัวอย่าง Unit Test ที่อธิบายได้ชัด

ตัวอย่างนี้คัดจาก expiryOverridesConnectionAndActiveFlagAtExactBoundary ตัว request ในคลาสมี expiresAt เท่ากับ 100 เราจึงตรวจว่าที่เวลา 99 ยังเป็นคำขอปัจจุบัน แต่เมื่อเวลาเท่ากับ 100 และ 101 ต้องไม่เป็นแล้ว assertTrue ผ่านเมื่อเงื่อนไขจริง assertFalse ผ่านเมื่อเงื่อนไขเท็จ กรณีนี้สำคัญเพราะช่วยตรวจขอบเขตเวลาพอดี ซึ่งมักผิดจากการใช้เครื่องหมายเปรียบเทียบผิด ถ้าถูกถาม Arrange Act Assert ให้ตอบว่า Arrange สร้าง request ที่หมดอายุ 100, Act เรียก isCurrentRequest ด้วยแต่ละเวลา, Assert ตรวจผล true/false

ไฟล์อ้างอิง:
- app/src/test/java/com/sosapppro/ui/SosStatusTest.kt
- app/src/main/java/com/sosapppro/ui/SosStatus.kt

## สไลด์ 17: Build และการสาธิตแอป

โปรเจกต์มี offlineDebug สำหรับ Room และ Nearby โดยไม่สร้าง Firebase client, emulatorDebug สำหรับ Firebase Emulator และ cloudDebug สำหรับบริการจริง แนะนำสาธิตเริ่มจากเปิดแอปสร้าง SOS ตรวจรายการในเครื่องและคิวซิงก์ แล้วจึงเปิด Nearby บนอุปกรณ์ทดสอบอีกเครื่องเพื่อดูรับและ ACK ถ้ามีบัญชีและเน็ตพร้อมจึงแสดงซิงก์ Cloud คำสั่ง Gradle ใช้จากโฟลเดอร์โปรเจกต์ APK จาก wrapper นี้อยู่ใต้ LOCALAPPDATA/SOSAppPro/build/app/outputs/apk ไม่ควรทดลองส่งคำขอที่อาจสร้างความเข้าใจผิดกับผู้ใช้ภายนอกขณะนำเสนอ

ไฟล์อ้างอิง:
- gradlew.ps1
- app/build.gradle.kts
- README.md

## สไลด์ 18: ข้อจำกัดและสิ่งที่ควรอธิบายให้อาจารย์

ประเด็นสรุปสำหรับตอบคำถาม: 1 บันทึกลงเครื่องก่อนเพราะไม่ต้องรออินเทอร์เน็ต 2 transaction ช่วยให้ข้อมูลกับคิวไปด้วยกัน 3 revision กันข้อมูลเก่าย้อนสถานะ 4 ACK แยกว่าบันทึกที่ปลายทางแล้วจากการส่งวิทยุสำเร็จ 5 ลายเซ็น SOS ตรวจการแก้ไขแต่ไม่ปกปิดเนื้อหา 6 ผล unit test เป็นการตรวจ logic ไม่ยืนยันวิทยุจริงทุกสถานการณ์ ระยะและความสำเร็จของ Nearby ขึ้นกับเครื่อง สิทธิ์ สภาพแวดล้อมและระบบจัดการพลังงาน แผนที่ออฟไลน์ครอบคลุมเฉพาะแพ็กที่มี ไม่ใช่ทั่วโลก ต้นแบบยังไม่ใช่ระบบรับรองสำหรับใช้ในเหตุฉุกเฉินจริง หากเวลาจำกัดให้สาธิต flow บันทึก SOS, ดูคิว และอธิบายสถานะก่อน

ไฟล์อ้างอิง:
- app/src/main/java/com/sosapppro/domain/Protocol.kt
- app/src/main/java/com/sosapppro/relay/NearbyRelay.kt
- app/src/main/java/com/sosapppro/location/OfflineMapStore.kt
- README.md
- output/unit-test-submission-2026-10-26/test-case-output.txt
