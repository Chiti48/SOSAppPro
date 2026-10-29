import fs from 'node:fs/promises';
import path from 'node:path';
import { pathToFileURL } from 'node:url';
import { Presentation, PresentationFile } from '@oai/artifact-tool';

const root = 'C:/Users/gtsgr/SOSAppPro';
const tmp = path.join(root, '.codex-presentation-sos');
const out = path.join(root, 'output/presentation-sos');
const skill = 'C:/Users/gtsgr/.codex/plugins/cache/openai-primary-runtime/presentations/26.1025.11240/skills/presentations';
const py = 'C:/Users/gtsgr/.cache/codex-runtimes/codex-primary-runtime/dependencies/python/python.exe';
const fontPolicy = { basis: 'design', families: ['Leelawadee UI', 'Consolas'] };
const p = Presentation.create({slideSize:{width:1280,height:720}});
const C={ink:'#172F40', muted:'#526879', red:'#C92B50', paper:'#F7F8FA', dark:'#142735', light:'#EAF0F5', pink:'#FFBFCF'};
const base='app/src/main/java/com/sosapppro/';
const all=[];
function txt(s,text,x,y,w,h,size=29,color=C.ink,bold=false,mono=false){
 const b=s.shapes.add({geometry:'textbox',position:{left:x,top:y,width:w,height:h},fill:'none',line:{fill:'none',width:0,style:'solid'}});
 b.text=text;
 b.text.style={typeface:mono?'Consolas':'Leelawadee UI',fontSize:size,color,bold};
 return b;
}
async function photo(s,file,x,y,w,h){const b=await fs.readFile(path.join(root,file)); s.images.add({blob:b.buffer.slice(b.byteOffset,b.byteOffset+b.byteLength),contentType:'image/png',alt:'ภาพหน้าจอ SOSAppPro จากไฟล์หลักฐานในโปรเจกต์',fit:'contain',position:{left:x,top:y,width:w,height:h}});}
function page(title,{dark=false,notes='',sources=[]}={}){
 const s=p.slides.add(); s.background.fill=dark?C.dark:C.paper;
 txt(s,title,60,38,1160,90,44,dark?'#FFFFFF':C.ink,true);
 txt(s,String(p.slides.items.length).padStart(2,'0'),1180,671,55,28,16,dark?'#A6BAC9':C.muted);
 const sourceText=sources.map(f=>path.join(root,f).replaceAll('\\','/')).join('\n');
 s.speakerNotes.text=notes+'\n\nแหล่งอ้างอิงในโปรเจกต์:\n'+sourceText;
 all.push({title,notes,sources,slide:s}); return s;
}
function points(s,items,{x=62,y=165,w=1120,gap=98,dark=false,size=30}={}){items.forEach((t,i)=>txt(s,t,x,y+i*gap,w,gap-12,size,dark?C.light:C.ink));}
function code(s,text,{x=62,y=160,w=765,h=430,size=23}={}){txt(s,text,x,y,w,h,size,'#EFF6FA',false,true);}
function label(s,text,dark=false){txt(s,text,62,634,1100,30,16,dark?'#AEC2CE':C.muted);}

let s=page('SOSAppPro',{notes:'เปิดการนำเสนอ: SOSAppPro เป็นแอป Android ต้นแบบสำหรับบันทึกคำขอความช่วยเหลือ สื่อสารกับเครื่องใกล้เคียง และซิงก์ข้อมูลเมื่อมีอินเทอร์เน็ต จุดสำคัญคือข้อมูลเริ่มที่เครื่องผู้ใช้ก่อน การส่งต่อกับการซิงก์เป็นงานคนละส่วน วันนี้จะอธิบายโค้ดหลักและเครื่องมือที่ใช้ ใช้เวลาประมาณ 12–15 นาที ภาพหน้าจอเป็นภาพจากการตรวจแอปที่เก็บไว้ในโปรเจกต์ ไม่ใช่ภาพการทดสอบสดในวันนำเสนอ',sources:['app/build.gradle.kts','output/verification/settings-theme/ui-review/01-home.png']});
txt(s,'โค้ดหลักและเครื่องมือพัฒนา',62,200,770,80,46,C.ink,true);
txt(s,'ระบบ SOS ที่บันทึกในเครื่อง\nส่งต่อผ่าน Nearby และซิงก์กับ Cloud',62,325,740,150,34);
txt(s,'Android  •  เวอร์ชัน 0.10.8',62,555,710,45,25,C.muted);
await photo(s,'output/verification/settings-theme/ui-review/01-home.png',880,95,290,574);

s=page('ความสามารถหลักของแอป',{notes:'เริ่มจากการใช้งานจริง ผู้ใช้ส่ง SOS ด่วนหรือกรอกข้อความได้ หากยังไม่มีพิกัด แอปยังบันทึกคำขอได้ แล้วอัปเดตพิกัดภายหลังเมื่อได้รับข้อมูลที่เหมาะสม มีแชตทั้ง Cloud และ Nearby มีศูนย์กู้ภัยสำหรับจัดการเคสและมีแผนที่ออฟไลน์ที่อ่านไฟล์แผนที่ในเครื่อง ทั้งหมดเป็นความสามารถของต้นแบบ ไม่ใช่ระบบเชื่อมศูนย์รับแจ้งเหตุอย่างเป็นทางการ',sources:[base+'MainActivity.kt',base+'ui/SosAppScreen.kt',base+'location/OfflineMapStore.kt','output/verification/settings-theme/ui-review/02-sos.png']});
points(s,['ส่ง SOS พร้อมข้อความและพิกัดเมื่อพร้อม','รับและส่งต่อคำขอผ่านเครือข่ายใกล้ตัว','แชตและจัดการเคสช่วยเหลือ','เก็บข้อมูลในเครื่อง พร้อมคิวรอซิงก์'],{w:770,gap:102});
await photo(s,'output/verification/settings-theme/ui-review/02-sos.png',900,136,255,505);

s=page('เครื่องมือพัฒนาและสร้าง APK',{notes:'แยกเครื่องมือพัฒนาออกจากไลบรารีในแอป ภาษาแอปคือ Kotlin ส่วน Cloud Functions เป็น JavaScript บน Node.js 22 โปรเจกต์ใช้ Gradle Wrapper 8.13, Android Gradle Plugin 8.13.2 และ Kotlin plugin 2.2.10 README ระบุ Android Studio สำหรับตั้งค่า SDK แต่ build ที่ตรวจได้ในแชตใช้ PowerShell กับ Gradle มี Android SDK และ ADB สำหรับติดตั้ง APK และตรวจเครื่อง JDK บนเครื่องที่รันทดสอบเป็น 21 ส่วน compileOptions และ jvmTarget ตั้งเป็น 17 ใช้ Codex ช่วยตรวจโค้ด รันทดสอบและจัดเอกสารในงานนี้ Git ใช้จัดการเวอร์ชันของโค้ด ไม่ใช่ส่วนประกอบ runtime ของแอป',sources:['build.gradle.kts','gradle/wrapper/gradle-wrapper.properties','gradlew.ps1','README.md','functions/package.json','app/build.gradle.kts']});
points(s,['Kotlin 2.2.10    ภาษาแอป Android','Gradle 8.13 + AGP 8.13.2    คอมไพล์และสร้าง APK','Android SDK 36 + ADB    build และติดตั้งบนมือถือ','PowerShell + JDK 21    รันคำสั่งในเครื่องพัฒนา','Git และ Codex    จัดการโค้ดและช่วยงานพัฒนา'],{gap:88,size:28});
label(s,'Android Studio ใช้เปิดและพัฒนาโปรเจกต์ได้ • Java/Kotlin bytecode target = 17');

s=page('ไลบรารีและบริการที่แอปใช้',{notes:'Jetpack Compose และ Material 3 สร้างหน้าจอแบบ declarative ส่วน Room 2.8.5 จัดเก็บข้อมูล SQLite ในเครื่อง Coroutines และ Flow รองรับงานเบื้องหลังกับการเปลี่ยนแปลงข้อมูล WorkManager 2.10.1 จัดคิวซิงก์ที่ต้องมีเน็ต Nearby Connections 19.3.0 เป็นช่องทางสื่อสารกับอุปกรณ์ใกล้เคียง MapLibre 13.7.1 ใช้แสดงแผนที่ Firebase Auth จัดการบัญชี Firestore เก็บข้อมูล Cloud Storage เก็บไฟล์ และ FCM ใช้ส่ง push notification Cloud Functions อยู่ฝั่งเซิร์ฟเวอร์ ไม่ได้ทำงานอยู่ใน APK',sources:['app/build.gradle.kts','functions/package.json']});
points(s,['หน้าจอ    Jetpack Compose และ Material 3','ข้อมูลในเครื่อง    Room, Coroutines และ Flow','งานเบื้องหลัง    WorkManager','เครือข่ายและแผนที่    Nearby Connections, MapLibre','Cloud    Firebase Auth, Firestore, Storage และ FCM'],{gap:88,size:28});
label(s,'Cloud Functions ใช้ JavaScript บน Node.js 22');

s=page('โครงสร้างโค้ดและหน้าที่',{notes:'หน้าจอใน MainActivity กับ ui เรียก repository เพื่อเปลี่ยนข้อมูล AppGraph และ LocalSession ใน SOSApplication สร้างและเชื่อม dependencies ด้วยตนเอง ไม่พบความจำเป็นต้องอ้างว่าโปรเจกต์ใช้ Hilt หรือ MVVM เต็มรูปแบบ repository ควบคุมกฎและ transaction, domain กำหนดรูปแบบและการตรวจ SOS, Room เก็บข้อมูล ส่วน relay กับ cloud จัดการส่งต่อและซิงก์คนละช่องทาง เมื่อ Room เปลี่ยนค่า Flow จะส่งข้อมูลกลับให้ Compose',sources:[base+'MainActivity.kt',base+'SOSApplication.kt',base+'data/SosRepository.kt',base+'data/Database.kt']});
points(s,['01   MainActivity และ ui/    รับคำสั่งและแสดงสถานะ','02   AppGraph / LocalSession    เชื่อมบริการและแยกบัญชี','03   SosRepository + domain/    กฎข้อมูลและลายเซ็น','04   Room + Outbox    บันทึกคำขอและคิวซิงก์','05   relay/ และ cloud/    ส่งต่อ Nearby และอัปโหลด'],{gap:88,size:28});

s=page('หน้าจอเปลี่ยนตามข้อมูลด้วย Flow',{dark:true,notes:'อธิบายโค้ดทีละส่วน messages คือ Flow จาก DAO ที่ repository เปิดให้หน้าจอใช้ collectAsState แปลงค่าที่ไหลเข้ามาเป็น Compose State โดยเริ่มจากรายการว่าง เมื่อบันทึกหรือรับ SOS ใหม่ Room ส่งค่าล่าสุดและ Compose ปรับหน้าจอ ไม่ต้องดึงข้อมูลใหม่ทุกครั้งด้วยปุ่ม refresh ส่วนงานฐานข้อมูลและเครือข่ายทำผ่าน coroutine โค้ดบนสไลด์คัดบางส่วนและจัดบรรทัดเพื่อให้อ่านง่าย',sources:[base+'MainActivity.kt',base+'data/SosRepository.kt',base+'data/Database.kt']});
code(s,'val messages by session.repository.messages\n    .collectAsState(initial = emptyList())\n\nval outbox by session.repository.outbox\n    .collectAsState(initial = emptyList())\n\n// SosRepository\nval messages = dao.observeMessages()\nval outbox = dao.observeOutbox()',{w:815});
points(s,['Flow ส่งข้อมูลล่าสุด','State ทำให้ UI อัปเดต','คิวซิงก์แสดงจากฐานข้อมูล'],{x:910,w:305,y:175,gap:130,dark:true,size:28});
label(s,'MainActivity.kt และ SosRepository.kt • คัดบางส่วน',true);

s=page('แบบจำลองข้อมูล SOS',{notes:'หนึ่ง SOS มี id ที่คงเดิมเพื่อระบุเหตุการณ์ originNodeId คือ fingerprint ของกุญแจสาธารณะของต้นทาง localUuid เป็นตัวระบุโปรไฟล์อุปกรณ์ revision เพิ่มทุกครั้งที่เปลี่ยนข้อมูลเพื่อแยกฉบับใหม่เก่า ส่วน active, deleted และ expiresAt มีหน้าที่ต่างกัน deleted เป็น tombstone เพื่อไม่ให้ข้อความที่ซ่อนไปแล้วกลับมาจากการส่งต่อ มี payload เก็บ SignedSos, peerAckRevision และ cloudAckRevision แยกหลักฐานการรับของ peer กับ Cloud และ OutboxEntity เก็บ revision ที่ต้องอัปโหลด',sources:[base+'domain/Protocol.kt',base+'data/Database.kt']});
points(s,['id และ originNodeId    ระบุเหตุการณ์และต้นทาง','revision    ลำดับฉบับของข้อมูล','active / deleted / expiresAt    สถานะและอายุคำขอ','พิกัด + accuracy + capturedAt    ตำแหน่งพร้อมเวลา','peerAckRevision / cloudAckRevision    หลักฐานรับข้อมูล'],{gap:88,size:28});

s=page('บันทึก SOS และคิวซิงก์พร้อมกัน',{dark:true,notes:'saveSos ทำงานภายใน db.withTransaction และเรียก saveOwned โค้ดบนสไลด์เป็น saveOwned ที่คัดและจัดบรรทัดใหม่ signer.sign สร้างข้อมูลที่ลงลายเซ็น entity แปลงเป็นแถวฐานข้อมูล จากนั้น insert หรือ update และ enqueue งาน Cloud ใน transaction เดียวกัน ถ้าฐานข้อมูลล้มเหลวระหว่างทาง transaction จะไม่เหลือข้อมูลเพียงครึ่งเดียว จุดนี้ช่วยป้องกันมี SOS แต่ไม่มีงานซิงก์ ข้อมูลถูกเก็บก่อนรออินเทอร์เน็ต แต่การบันทึกสำเร็จยังไม่เท่ากับผู้รับได้รับแล้ว',sources:[base+'data/SosRepository.kt']});
code(s,'val signed = signer.sign(body)\nval next = entity(signed, true, MAX_HOPS)\n\nif (old == null) dao.insertMessage(next)\nelse dao.updateMessage(next)\n\ndao.enqueue(OutboxEntity(\n    "MESSAGE:${body.id}", "MESSAGE",\n    body.id, body.revision\n))',{w:820,size:24});
points(s,['ลงลายเซ็นก่อนเก็บ','เขียนข้อมูลพร้อม Outbox','saveSos ครอบด้วย\ndb.withTransaction'],{x:920,w:290,y:170,gap:140,dark:true,size:28});
label(s,'SosRepository.kt: saveOwned() เรียกภายใน transaction ของ saveSos()',true);

s=page('รับเฉพาะฉบับใหม่จากต้นทางเดิม',{dark:true,notes:'acceptsUpdate ใช้ revision เปรียบเทียบฉบับข้อมูลแทนการใช้เวลาของแต่ละเครื่อง ต้องเป็น originNodeId, localUuid และ createdAt เดิม ฉบับใหม่ต้องมี revision มากกว่า ข้อมูลที่ deleted แล้วต้องคง deleted และข้อมูลที่ปิด active แล้วเปิดกลับไม่ได้ผ่านการอัปเดตจาก peer ก่อนถึงกฎนี้ receive เรียก signed.verify เพื่อตรวจข้อมูล ลายเซ็น ECDSA และ fingerprint ของ public key การลงลายเซ็นช่วยตรวจการแก้ไขข้อมูล แต่ไม่ได้ยืนยันตัวตนทางราชการและไม่ได้เข้ารหัสข้อความ SOS',sources:[base+'domain/Protocol.kt',base+'data/SosRepository.kt',base+'data/DeviceIdentity.kt']});
code(s,'current == null ||\n  (current.originNodeId == incoming.originNodeId &&\n   current.localUuid == incoming.localUuid &&\n   current.createdAt == incoming.createdAt &&\n   incoming.revision > current.revision &&\n   (!current.deleted || incoming.deleted) &&\n   (!incoming.active || current.active))',{w:850,size:23});
points(s,['ต้นทางต้องตรงกัน','revision ต้องเพิ่ม','ปิดหรือลบแล้ว\nไม่ย้อนสถานะ'],{x:940,w:270,y:170,gap:140,dark:true,size:28});
label(s,'Protocol.kt: นิพจน์ใน acceptsUpdate() • receive() ตรวจลายเซ็นก่อนใช้กฎนี้',true);

s=page('Nearby ยืนยันหลังบันทึกลงเครื่อง',{dark:true,notes:'NearbyRelay รับ packet แล้วเรียก repo.receive ซึ่งตรวจลายเซ็น อายุข้อมูล hops และกฎ revision จากนั้นบันทึก Room ให้เสร็จ จึงส่ง ACK กลับไปพร้อม messageId, revision และ digest เพื่อระบุข้อมูลฉบับที่รับจริง การส่ง payload สำเร็จในวิทยุเพียงอย่างเดียวไม่เพียงพอที่จะนับว่าบันทึกแล้ว หลังรับข้อมูลจะ requestSosFlush เพื่อพยายามส่งต่อ ส่วน hops ลดลงทุกครั้งและเริ่มที่ MAX_HOPS 8 แอปจัดการหลายทอดเอง Nearby ไม่ได้ให้ multi-hop โดยอัตโนมัติ',sources:[base+'relay/NearbyRelay.kt',base+'data/SosRepository.kt',base+'domain/Protocol.kt']});
code(s,'if (repo.receive(signed, packet.hops)) {\n    repo.peerAck(\n        signed.body.id, signed.body.revision,\n        signed.digest(), endpointId\n    )\n    send(endpointId, Packet("ACK",\n        messageId = signed.body.id,\n        revision = signed.body.revision,\n        digest = signed.digest()))\n    requestSosFlush()\n}',{w:850,size:23,h:450});
points(s,['ตรวจแล้วบันทึก','ส่ง ACK ของฉบับนั้น','ส่งต่อโดยลด hops'],{x:940,w:270,y:175,gap:145,dark:true,size:28});
label(s,'NearbyRelay.kt: การรับแพ็กเก็ตชนิด SOS • คัดบางส่วน',true);

s=page('Cloud Sync ทำงานเมื่อเครือข่ายพร้อม',{dark:true,notes:'WorkManager ได้ constraints ว่าต้องมีเครือข่าย connected และตั้ง exponential backoff เริ่มหนึ่งนาที Worker อ่าน Outbox แล้วเช็กว่า revision ยังเป็นฉบับล่าสุดก่อน upload อัปโหลดสำเร็จจึงเรียก cloudAck เพื่อลบงานที่ตรง revision ถ้าเครือข่ายล้มเหลวให้ Result.retry แต่ข้อผิดพลาดสิทธิ์หรือข้อมูลไม่ถูกต้องจะถูก BLOCKED เพื่อให้แก้สาเหตุ ไม่วน retry ไปเรื่อย หากยังไม่ล็อกอินหรือไม่มี Cloud config จะรอไว้ โค้ดบนสไลด์เป็นช่วงอัปโหลดภายใน try ของ Worker',sources:[base+'cloud/CloudSyncWorker.kt',base+'cloud/CloudBackend.kt',base+'data/SosRepository.kt']});
code(s,'withTimeout(30_000) {\n    graph.cloud.upload(\n        entry, latestUser, message\n    )\n}\nrepo.cloudAck(entry)',{w:800,size:27,h:310});
points(s,['อ่านรายการจาก Outbox','อัปโหลดสำเร็จจึง ACK','เน็ตขัดข้องให้ retry','สิทธิ์ผิดให้ BLOCKED'],{x:920,w:290,y:160,gap:104,dark:true,size:27});
label(s,'CloudSyncWorker.kt: doWork() • timeout ต่อการอัปโหลด 30 วินาที',true);

s=page('สถานะ SOS แยกจากการเชื่อมต่อ',{dark:true,notes:'อ่าน when จากบนลงล่าง ถ้าปิดหรือ deleted ให้ CLOSED ก่อน ถ้า expiresAt น้อยกว่าหรือเท่ากับตอนนี้ให้ EXPIRED แม้ยังเชื่อมต่ออยู่ ถ้าเป็นคำขอคนอื่นและไม่พบต้นทางใน connectedNodeIds ให้ UNCONFIRMED ส่วนกรณีที่เหลือ ACTIVE ดังนั้นการหลุดสัญญาณไม่ควรไปแก้ active ของคำขอที่คนอื่นลงลายเซ็นไว้ และคำขอของเราเองยังเปิดอยู่ขณะออฟไลน์ได้ โค้ดนี้มี unit test ตรวจขอบเขตเวลาหมดอายุพอดีด้วย',sources:[base+'ui/SosStatus.kt','app/src/test/java/com/sosapppro/ui/SosStatusTest.kt']});
code(s,'when {\n    !active || deleted -> SosStatus.CLOSED\n    expiresAt <= now -> SosStatus.EXPIRED\n    !mine && originNodeId !in connectedNodeIds\n        -> SosStatus.UNCONFIRMED\n    else -> SosStatus.ACTIVE\n}',{w:850,size:24});
points(s,['ปิดแล้ว','หมดอายุแล้ว','ยังยืนยันต้นทางไม่ได้','คำขอยังเปิดอยู่'],{x:940,w:270,y:160,gap:104,dark:true,size:28});
label(s,'SosStatus.kt: นิพจน์ when ใน MessageEntity.displayStatus()',true);

s=page('ตำแหน่งสดและแผนที่ออฟไลน์',{notes:'GpsFix ใช้พิกัดพร้อม accuracy และ capturedAt การแชร์ตำแหน่งในแชตมี LocationPoint ที่ตรวจละติจูด ลองจิจูด session และ sequence โดย stale มองพิกัดเกิน 90 วินาทีหรืออยู่อนาคตเกิน 30 วินาทีเป็นข้อมูลเก่า collapseLocations ใช้เจ้าของและ session แยกกลุ่ม แล้วเลือก sequence ใหม่สุด จึงไม่ให้แพ็กเก็ตเก่าทำให้การแชร์ที่หยุดแล้วกลับมา ส่วน OfflineMapStore ติดตั้งแพ็ก MBTiles ที่มากับแอปและนำเข้าเพิ่มได้ MapLibre แสดงแผนที่ได้เฉพาะข้อมูลพื้นที่และระดับซูมที่มีในแพ็ก ภาพเป็นหลักฐานตัวอย่างแผนที่จากโปรเจกต์',sources:[base+'data/GpsFix.kt',base+'location/LocationPoint.kt',base+'location/OfflineMapStore.kt',base+'location/LocationMapActivity.kt','output/verification/offline-map-native.png']});
points(s,['พิกัดมีเวลาและค่าความแม่นยำ','sequence ช่วยเลือกตำแหน่งล่าสุด','MapLibre แสดงแผนที่จาก MBTiles','ออฟไลน์ได้ในพื้นที่ที่มีข้อมูลแผนที่'],{w:660,gap:108,size:29});
await photo(s,'output/verification/offline-map-native.png',770,160,440,450);

s=page('แชต บัญชี และการแจ้งเตือน',{notes:'ChatService เป็นแชตผ่าน Cloud ส่วน DirectChatService และ MeshChatService ดูแล Nearby และการส่งต่อซองข้อมูลหลายทอด parseChatInvite รับ UUID เดียวจากข้อความเชิญและปฏิเสธข้อความกำกวม MeshProtocol ใช้ AES-GCM เข้ารหัสเนื้อหาซองและเข้ารหัสกุญแจสำหรับผู้รับ อย่าสรุปว่าทุกช่องทางแชตเป็น end-to-end เหมือนกัน LocalSession แยกฐานข้อมูล กุญแจและไฟล์ตาม workspace ของบัญชี และ requireSwitchAllowed บังคับหยุดแชร์ตำแหน่งกับปิด SOS ก่อนเปลี่ยนบัญชี Cloud Functions ฟังการเปลี่ยนแปลง Firestore แล้วเรียก FCM สำหรับ push ส่วน Android ใช้ PushMessagingService และการแจ้งเตือนภายในเครื่อง',sources:[base+'chat/ChatService.kt',base+'chat/MeshChatService.kt',base+'chat/MeshProtocol.kt',base+'chat/ChatInvites.kt',base+'SOSApplication.kt','functions/index.js',base+'push/PushMessagingService.kt','firestore.rules']});
points(s,['ChatService    ห้อง Cloud และรหัสเชิญ','DirectChatService / MeshChatService    แชต Nearby','LocalSession    แยกข้อมูลและบริการตามบัญชี','Firestore Rules    จำกัดสิทธิ์เจ้าของและสมาชิกห้อง','Cloud Functions + FCM    แจ้งเตือนเหตุการณ์จาก Cloud'],{gap:88,size:27});

s=page('ผล Unit Test ของโปรเจกต์',{notes:'ผลนี้อ้างอิงรอบที่รันจริงวันที่ 26 ตุลาคม 2026 ซึ่งมี 20 tests ผ่านครบ ไม่ใช่การรันใหม่วันที่สร้างสไลด์ แบ่งเป็น ConnectionRecovery 3, ChatInvites 2, LocationPoint 2, Protocol 5, RescueModels 3 และ SosStatus 5 หนึ่งเมธอด @Test นับหนึ่งเคส แม้มีหลาย assertions หรือ loop ภายใน ผล unit test พิสูจน์ logic ที่ถูกตรวจเท่านั้น ไม่ใช่หลักฐานว่า Bluetooth หรือการแจ้งเตือนทำงานได้ทุกสภาพแวดล้อม',sources:['output/unit-test-submission-2026-10-26/test-case-output.txt','output/unit-test-submission-2026-10-26/gradle-output.txt','app/src/test/java/com/sosapppro/ui/SosStatusTest.kt']});
txt(s,'20 / 20',62,152,650,160,112,C.red,true);
txt(s,'ผ่านทั้งหมด  ไม่มี Fail หรือ Skip',66,320,680,60,32);
txt(s,'ผลรันจริงวันที่ 26 ตุลาคม 2026\nJUnit 4 บน JVM ด้วย Gradle',66,425,680,100,28,C.muted);
points(s,['Protocol  5','SOS Status  5','Connection Recovery  3','Rescue Models  3','Location  2   /   Chat Invite  2'],{x:805,w:410,y:170,gap:80,size:25});
label(s,'คำสั่ง: :app:testOfflineDebugUnitTest • ผลรอบเดิมที่จัดทำส่งอาจารย์');

s=page('ตัวอย่าง Unit Test ที่อธิบายได้ชัด',{dark:true,notes:'ตัวอย่างนี้คัดจาก expiryOverridesConnectionAndActiveFlagAtExactBoundary ตัว request ในคลาสมี expiresAt เท่ากับ 100 เราจึงตรวจว่าที่เวลา 99 ยังเป็นคำขอปัจจุบัน แต่เมื่อเวลาเท่ากับ 100 และ 101 ต้องไม่เป็นแล้ว assertTrue ผ่านเมื่อเงื่อนไขจริง assertFalse ผ่านเมื่อเงื่อนไขเท็จ กรณีนี้สำคัญเพราะช่วยตรวจขอบเขตเวลาพอดี ซึ่งมักผิดจากการใช้เครื่องหมายเปรียบเทียบผิด ถ้าถูกถาม Arrange Act Assert ให้ตอบว่า Arrange สร้าง request ที่หมดอายุ 100, Act เรียก isCurrentRequest ด้วยแต่ละเวลา, Assert ตรวจผล true/false',sources:['app/src/test/java/com/sosapppro/ui/SosStatusTest.kt',base+'ui/SosStatus.kt']});
code(s,'// request.expiresAt = 100\nassertTrue(request.isCurrentRequest(99))\nassertFalse(request.isCurrentRequest(100))\nassertFalse(request.isCurrentRequest(101))\n\n// implementation\nactive && !deleted && expiresAt > now',{w:850,size:25});
points(s,['99  ยังไม่หมดอายุ','100  หมดอายุพอดี','101  หมดอายุแล้ว'],{x:940,w:270,y:170,gap:135,dark:true,size:28});
label(s,'SosStatusTest.kt และ SosStatus.kt • คัดบางส่วน พร้อมคอมเมนต์อธิบาย fixture',true);

s=page('Build และการสาธิตแอป',{notes:'โปรเจกต์มี offlineDebug สำหรับ Room และ Nearby โดยไม่สร้าง Firebase client, emulatorDebug สำหรับ Firebase Emulator และ cloudDebug สำหรับบริการจริง แนะนำสาธิตเริ่มจากเปิดแอปสร้าง SOS ตรวจรายการในเครื่องและคิวซิงก์ แล้วจึงเปิด Nearby บนอุปกรณ์ทดสอบอีกเครื่องเพื่อดูรับและ ACK ถ้ามีบัญชีและเน็ตพร้อมจึงแสดงซิงก์ Cloud คำสั่ง Gradle ใช้จากโฟลเดอร์โปรเจกต์ APK จาก wrapper นี้อยู่ใต้ LOCALAPPDATA/SOSAppPro/build/app/outputs/apk ไม่ควรทดลองส่งคำขอที่อาจสร้างความเข้าใจผิดกับผู้ใช้ภายนอกขณะนำเสนอ',sources:['gradlew.ps1','app/build.gradle.kts','README.md']});
points(s,['offlineDebug    ข้อมูลในเครื่องและ Nearby','emulatorDebug    ทดสอบกับ Firebase Emulator','cloudDebug    ใช้ Firebase จริงและบัญชีผู้ใช้'],{y:145,gap:80,size:28});
txt(s,'คำสั่งใน PowerShell จากโฟลเดอร์โปรเจกต์',62,421,1110,45,26,C.red,true);
txt(s,'.\\gradlew.ps1 :app:assembleOfflineDebug\n.\\gradlew.ps1 :app:testOfflineDebugUnitTest',62,489,1150,110,25,C.ink,false,true);

s=page('ข้อจำกัดและสิ่งที่ควรอธิบายให้อาจารย์',{notes:'ประเด็นสรุปสำหรับตอบคำถาม: 1 บันทึกลงเครื่องก่อนเพราะไม่ต้องรออินเทอร์เน็ต 2 transaction ช่วยให้ข้อมูลกับคิวไปด้วยกัน 3 revision กันข้อมูลเก่าย้อนสถานะ 4 ACK แยกว่าบันทึกที่ปลายทางแล้วจากการส่งวิทยุสำเร็จ 5 ลายเซ็น SOS ตรวจการแก้ไขแต่ไม่ปกปิดเนื้อหา 6 ผล unit test เป็นการตรวจ logic ไม่ยืนยันวิทยุจริงทุกสถานการณ์ ระยะและความสำเร็จของ Nearby ขึ้นกับเครื่อง สิทธิ์ สภาพแวดล้อมและระบบจัดการพลังงาน แผนที่ออฟไลน์ครอบคลุมเฉพาะแพ็กที่มี ไม่ใช่ทั่วโลก ต้นแบบยังไม่ใช่ระบบรับรองสำหรับใช้ในเหตุฉุกเฉินจริง หากเวลาจำกัดให้สาธิต flow บันทึก SOS, ดูคิว และอธิบายสถานะก่อน',sources:[base+'domain/Protocol.kt',base+'relay/NearbyRelay.kt',base+'location/OfflineMapStore.kt','README.md','output/unit-test-submission-2026-10-26/test-case-output.txt']});
points(s,['บันทึกสำเร็จ ยังต้องแยกจากการส่งถึงผู้รับ','Nearby ขึ้นกับอุปกรณ์ สิทธิ์และสภาพแวดล้อม','ลายเซ็น SOS ตรวจการแก้ไข แต่เนื้อหายังอ่านได้','Unit Test ยืนยันเฉพาะ logic ที่ทดสอบ','ระบบนี้เป็นต้นแบบสำหรับพัฒนาและทดสอบ'],{gap:88,size:29});

await fs.mkdir(out,{recursive:true});
await fs.mkdir(path.join(tmp,'previews'),{recursive:true});
await (await PresentationFile.exportPptx(p)).save(path.join(tmp,'candidate.pptx'));
await fs.writeFile(path.join(out,'SOSAppPro-speaker-guide-TH.md'), '# บทพูดและคำอธิบายโค้ด SOSAppPro\n\nเวลาแนะนำ 12–15 นาที ใช้คู่กับ PowerPoint 18 สไลด์\n\n'+all.map((d,i)=>`## สไลด์ ${i+1}: ${d.title}\n\n${d.notes}\n\nไฟล์อ้างอิง:\n${d.sources.map(f=>'- '+f).join('\n')}\n`).join('\n'), 'utf8');
for(let i=0;i<p.slides.items.length;i++){
 const b=await p.export({slide:p.slides.items[i],format:'png',scale:1});
 await fs.writeFile(path.join(tmp,'previews',`slide-${String(i+1).padStart(2,'0')}.png`),new Uint8Array(await b.arrayBuffer()));
 console.log('Rendered slide',i+1);
}
const {finalizePresentation}=await import(pathToFileURL(path.join(skill,'container_tools/artifact_tool_utils.mjs')).href);
const result=await finalizePresentation({workspaceDir:root,candidatePath:path.join(tmp,'candidate.pptx'),finalPath:path.join(out,'SOSAppPro-project-presentation-TH.pptx'),pythonExecutable:py,integrityValidatorPath:path.join(skill,'container_tools/inspect_presentation_package_integrity.py'),layoutValidatorPath:path.join(skill,'container_tools/inspect_presentation_layout_geometry.py'),layoutArgs:['--expected-slide-size-emu','12192000,6858000','--validate-bullet-geometry','--validate-heading-fit'],fontPolicy,verifyArtifactToolImport:true,receiptPath:path.join(tmp,'validation.json')});
console.log(JSON.stringify(result));
