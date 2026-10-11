import fs from 'node:fs/promises';
import path from 'node:path';
import {pathToFileURL} from 'node:url';
import {Presentation,PresentationFile} from '@oai/artifact-tool';
const ROOT='C:/Users/gtsgr/SOSAppPro';
const WORK=ROOT+'/output/system-review-060';
const BUILD=WORK+'/.build';
const OUT=WORK+'/deliverables';
const SKILL='C:/Users/gtsgr/.codex/plugins/cache/openai-primary-runtime/presentations/26.1007.11041/skills/presentations';
const PYTHON='C:/Users/gtsgr/.cache/codex-runtimes/codex-primary-runtime/dependencies/python/python.exe';
process.env.RUNTIME_NODE_MODULES='C:/Users/gtsgr/.cache/codex-runtimes/codex-primary-runtime/dependencies/node/node_modules';
const FONT='Leelawadee UI';
const C={ink:'#183544',teal:'#087F79',muted:'#547080',line:'#BED2D8',soft:'#E9F5F2',white:'#FFFFFF',bg:'#F7FAFA',amber:'#996413',red:'#AF3449'};
const content=JSON.parse(await fs.readFile(BUILD+'/slides.json','utf8'));
const p=Presentation.create({slideSize:{width:1280,height:720}});
const slides=[];
function text(s,str,x,y,w,h,size=27,color=C.ink,bold=false,align='left'){
 const sh=s.shapes.add({geometry:'textbox',name:str.slice(0,35),position:{left:x,top:y,width:w,height:h},fill:'none',line:{fill:'none',width:0}});
 sh.text=str;sh.text.style={typeface:FONT,fontSize:size,color,bold,alignment:align,verticalAlignment:'top',wrap:'square',autoFit:'none',insets:0};return sh;
}
function rect(s,label,x,y,w,h,{size=26,fill=C.soft,color=C.ink}={}){
 const sh=s.shapes.add({geometry:'rect',name:label.slice(0,40),position:{left:x,top:y,width:w,height:h},fill,line:{fill:C.teal,width:1.5,style:'solid'}});
 sh.text=label;sh.text.style={typeface:FONT,fontSize:size,color,alignment:'center',verticalAlignment:'middle',wrap:'square',autoFit:'none',insets:14};return sh;
}
function edge(s,a,b,from='right',to='left',dashed=false){return s.shapes.connect(a,b,{kind:'elbow',fromSide:from,toSide:to,line:{fill:C.teal,width:2,style:dashed?'dashed':'solid'},tail:{type:'arrow',width:'med',length:'med'}});}
function entity(s,title,fields,x,y,w,h){
 const b=rect(s,'',x,y,w,h,{fill:C.white});text(s,title,x+18,y+12,w-36,42,28,C.teal,true);
 text(s,fields.join('\n'),x+18,y+62,w-36,h-70,23,C.ink);return b;
}
function table(s,rows,widths,{x=64,y=160,h=440,size=25}={}){
 const t=s.tables.add({rows:rows.length,columns:rows[0].length,left:x,top:y,width:widths.reduce((a,b)=>a+b,0),height:h,columnWidths:widths,values:rows});
 t.borders.assign({fill:C.line,width:1,style:'solid'});
 for(let r=0;r<rows.length;r++)for(let c=0;c<rows[0].length;c++){
  const cell=t.getCell(r,c);cell.fill=r===0?C.teal:(r%2===0?C.bg:C.white);
  cell.text.style={typeface:FONT,fontSize:size,bold:r===0,color:r===0?C.white:C.ink,verticalAlignment:'middle',insets:{top:8,bottom:8,left:12,right:12},wrap:'square',autoFit:'none'};
 }
 return t;
}
async function img(s,f,x,y,w,h){const bytes=await fs.readFile(ROOT+'/'+f);s.images.add({blob:bytes.buffer.slice(bytes.byteOffset,bytes.byteOffset+bytes.byteLength),contentType:'image/png',alt:path.basename(f),fit:'contain',position:{left:x,top:y,width:w,height:h}});}
function newSlide(i,sub=''){
 const s=p.slides.add();s.background.fill=C.bg;
 if(i!==0){text(s,content[i].title,64,40,1152,68,44,C.ink,true);if(sub)text(s,sub,64,110,1140,44,23,C.muted);text(s,String(i+1).padStart(2,'0'),1164,676,52,25,18,C.muted,false,'right');}
 s.speakerNotes.text=content[i].notes+'\n\nแหล่งอ้างอิงในโครงการ:\n'+content[i].sources.map(f=>ROOT+'/'+f).join('\n');slides.push(s);return s;
}
let s=newSlide(0);s.background.fill=C.ink;
text(s,'SOSAppPro',72,145,1100,96,72,C.white,true);
text(s,'ภาพรวมระบบและ Schema',72,267,1100,78,46,C.white,true);
text(s,'รุ่น 0.6.0\n8 ตุลาคม 2026',76,420,1040,110,29,'#C9E1DF');
text(s,'Android สำหรับ SOS และการสื่อสารออฟไลน์',76,594,1100,48,28,'#C9E1DF');
s=newSlide(1,'แยกฟังก์ชันที่มีแล้วออกจากหลักฐานการทดสอบ');
table(s,[['ส่วนของแอป','พฤติกรรมปัจจุบัน','หลักฐาน'],['SOS และพิกัด','สร้าง / ปิด / รับ / ส่งต่อ','โค้ดและการทดสอบ'],['แชต Nearby','แตะ SOS เพื่อแชตตรง','ผู้ใช้ยืนยันสองเครื่อง'],['บัญชี Google','แยกประวัติบนเครื่องเดิม','ผู้ใช้ยืนยันการสลับ'],['Cloud และไฟล์','ห้อง 1:1 และไฟล์ ≤ 10 MiB','โค้ด + Emulator + IAM¹'],['การตั้งค่า','สถานะเครื่องและตัวกรอง','UI tests รุ่น 0.6.0']],[240,520,390],{h:432,size:25});
text(s,'¹ ยังแยกจากการทดสอบไฟล์ด้วย Google สองบัญชีจริงครบทุกกรณี',64,615,1140,35,22,C.muted);
s=newSlide(2);
text(s,'5 แท็บหลัก\nและหน้าตั้งค่าจากปุ่มเฟือง',64,170,500,120,32,C.teal,true);
text(s,'กากบาท = คำขอปิดแล้ว\n\nปุ่มสีเทา = ข้อมูลบันทึกแล้ว\n\nเมื่อแก้ไข ปุ่มกลับเป็นสีเขียว',64,330,480,225,28);
await img(s,'output/verification/settings-060/05-profile.png',605,145,275,500);
await img(s,'output/verification/settings-060/08-closed-sos.png',915,145,275,500);
text(s,'ภาพหน้าจอจากชุดทดสอบด้วยข้อมูลจำลอง',64,637,500,31,20,C.muted);
s=newSlide(3,'Room เป็นแหล่งข้อมูลหลักที่หน้าจอแสดงผล');
const ui=rect(s,'Compose UI\nMainActivity',440,160,400,90);
const graph=rect(s,'AppGraph / LocalSession',440,288,400,72);edge(s,ui,graph,'bottom','top');
const repo=rect(s,'SosRepository',64,412,320,72);const chat=rect(s,'DirectChatService\nChatService',480,412,320,90);const relay=rect(s,'NearbyRelay',896,412,320,72);
edge(s,graph,repo,'left','top');edge(s,graph,chat,'bottom','top');edge(s,graph,relay,'right','top');
const room=rect(s,'Room ของบัญชีปัจจุบัน',64,558,390,76);const cloud=rect(s,'WorkManager / Firebase',501,558,390,76);const near=rect(s,'Nearby peers',940,558,276,76);
edge(s,repo,room,'bottom','top');edge(s,chat,cloud,'bottom','top');edge(s,relay,near,'bottom','top');
// Diagram labels explain the additional shared store without crossing other nodes.
text(s,'ChatService และ DirectChatService อ่าน/เขียน Room ของ session เดียวกัน',64,648,1120,26,20,C.muted);
s=newSlide(4,'ส่งต่อแบบ store-and-forward ตาม revision, TTL และ hops');
const sosLabels=['บันทึก SOS\nและลงลายเซ็น','Room\n+ outbox','Nearby\npeer ที่ยืนยันแล้ว','ตรวจลายเซ็น\nและ revision','Room ผู้รับ\nแล้วตอบ ACK'];
let ns=sosLabels.map((t,i)=>rect(s,t,64+i*234,225,214,142,{size:27}));for(let i=0;i<4;i++)edge(s,ns[i],ns[i+1]);
text(s,'ข้อความ ≤ 240 ตัวอักษร',64,427,550,48,29,C.teal,true);
text(s,'อายุส่งต่อสูงสุด 24 ชั่วโมง\nเริ่มต้น 8 hops',64,493,540,100,28);
text(s,'ปิดคำขอ = revision ใหม่\nซ่อนประวัติ = เก็บ tombstone',680,427,530,122,29);
text(s,'ACK ของ peer ยืนยันการบันทึกที่เครื่องใกล้ตัว ยังไม่ใช่การรับเรื่องโดยเจ้าหน้าที่',64,629,1150,38,23,C.muted);
s=newSlide(5,'ส่งเฉพาะ nodeId ปลายทางผ่านการเชื่อมต่อ Nearby โดยตรง');
const a=rect(s,'1  แตะ SOS ที่ได้รับ\nอ่าน originNodeId',64,187,315,110);
const b=rect(s,'2  เปิดห้องส่วนตัว\ndirect_rooms',480,187,320,110);const c=rect(s,'3  บันทึก MESSAGE\ndirect_messages',896,187,320,110);edge(s,a,b);edge(s,b,c);
const q=rect(s,'4  Challenge / PROOF\nผูกกุญแจกับ connection',64,419,315,110);
const r=rect(s,'5  ส่งตรงเฉพาะผู้รับ\nที่พิสูจน์ตัวตนแล้ว',480,419,320,110);
const ack=rect(s,'6  ผู้รับ commit Room\nACK พร้อม digest',896,419,320,110);edge(s,q,r);edge(s,r,ack);
text(s,'แชตไม่เกิน 2,000 ตัวอักษร',64,583,560,40,28,C.teal,true);
text(s,'คิวลองซ้ำเมื่อยังไม่ได้ ACK และรับข้อความซ้ำโดยไม่เพิ่มแถว',64,628,1140,35,24,C.muted);
s=newSlide(6,'หนึ่งบัญชีมีฐานข้อมูลและกุญแจของตนเอง');
const auth=rect(s,'Firebase Auth\nUID ปัจจุบัน',64,245,300,160);
const mapping=rect(s,'AccountWorkspaces\nUID hash / workspace ID',470,245,320,160);edge(s,auth,mapping);
const wa=rect(s,'บัญชี A\nRoom A + Keystore A',910,163,306,118);const wb=rect(s,'บัญชี B\nRoom B + Keystore B',910,322,306,118);const wg=rect(s,'Guest\nRoom + Keystore แยก',910,481,306,118);
edge(s,mapping,wa);edge(s,mapping,wb);edge(s,mapping,wg);
text(s,'ปิด SOS ก่อนเปลี่ยนบัญชี\nหยุด Nearby และ listener เก่า\nกลับบัญชีเดิม เปิดประวัติเดิม',64,488,752,155,30);
s=newSlide(7,'ความสัมพันธ์เชิงตรรกะใน workspace เดียว ไม่ได้ประกาศ Room foreign keys');
const users=entity(s,'users  [PK: slot = 1]',['localUuid, nodeId, cloudUid?','displayName, rescuer, deleted','revision, syncedRevision'],64,173,500,194);
const messages=entity(s,'messages  [PK: id]',['originNodeId, payload, mine','revision, active, deleted, hops','expiresAt, peerAckRevision','cloudAckRevision'],706,173,510,218);
const outbox=entity(s,'outbox  [PK: key]',['type: USER / MESSAGE','entityId, revision','state, attempts, errorCode?'],64,443,500,185);
const receipts=entity(s,'peer_receipts',['PK: messageId + revision + peerId','receivedAt'],706,466,510,154);
edge(s,users,messages);edge(s,messages,receipts,'bottom','top');edge(s,users,outbox,'bottom','top',true);
text(s,'mine=true',584,237,114,32,20,C.muted);text(s,'outbox.entityId อ้าง localUuid หรือ message id ตาม type',64,649,1140,28,21,C.muted);
s=newSlide(8,'ข้อความแต่ละแถวทำหน้าที่เป็นคิวส่งด้วย');
const cr=entity(s,'chat_rooms  [Cloud]',['PK: accountUid + id','title, ownerUid, memberCount'],64,171,510,176);
const dr=entity(s,'direct_rooms  [Nearby]',['PK: nodeId ของคู่สนทนา','name, updatedAt'],706,171,510,176);
const cm=entity(s,'chat_messages  [Cloud]',['PK: accountUid + id','roomId, senderUid, text','state, serverAt, seen','localPath, storagePath, file metadata'],64,416,510,221);
const dm=entity(s,'direct_messages  [Nearby]',['PK: id','peerNodeId, text, payload','mine, delivered, seen','createdAt, receivedAt'],706,416,510,221);
edge(s,cr,cm,'bottom','top');edge(s,dr,dm,'bottom','top');
text(s,'accountUid + roomId',64,365,510,30,21,C.muted);text(s,'peerNodeId = nodeId',706,365,510,30,21,C.muted);
text(s,'แสดง field สำคัญ รายการ field ครบทุกตารางอยู่ในเอกสารประกอบ',64,652,1140,27,20,C.muted);
s=newSlide(9,'Firestore เก็บเอกสาร ส่วน Storage เก็บไฟล์แนบ');
text(s,'โปรไฟล์และ SOS ของเจ้าของ',64,168,650,45,31,C.teal,true);
text(s,'users/{uid}/devices/{localUuid}\n    localUuid, nodeId, displayName\n    revision, rescuer, deleted\n    messages/{messageId}\n        payload, revision, active, deleted',64,234,760,246,27);
text(s,'สมาชิกห้อง 1–2 บัญชี',865,171,350,42,28,C.teal,true);
text(s,'conversations/{roomId}\n    ownerUid\n    memberUids\n    title, createdAt',865,232,350,205,25);
text(s,'conversations/{roomId}/messages/{messageId}',64,520,1150,45,28,C.teal,true);
text(s,'senderUid, text, serverAt, fileName, mime, bytes, storagePath',64,570,1150,40,25);
text(s,'Storage: chat/{roomId}/{senderUid}/{messageId}',64,631,1150,37,26,C.muted);
s=newSlide(10,'งานเบื้องหลังทำงานตามเงื่อนไขเครือข่ายและสิทธิ์บัญชี');
const oa=rect(s,'SOS / โปรไฟล์\noutbox',64,197,310,106);const ow=rect(s,'CloudSyncWorker',480,197,310,106);const of=rect(s,'Firestore transaction\nแล้วบันทึก Cloud ACK',896,197,320,106);edge(s,oa,ow);edge(s,ow,of);
const ca=rect(s,'ข้อความ Cloud\nstate = PENDING',64,414,310,116);const cw=rect(s,'ChatSyncWorker\nไฟล์เข้า Storage ก่อน',480,414,310,116);const cf=rect(s,'Firestore message\nยืนยันด้วย serverAt',896,414,320,116);edge(s,ca,cw);edge(s,cw,cf);
text(s,'ChatService listener รับห้องและข้อความลง Room เมื่อ session ใช้งานอยู่',64,585,1150,40,26);
text(s,'ไฟล์: JPG / PNG / WebP / PDF / TXT ขนาดสูงสุด 10 MiB ต่อไฟล์',64,635,1150,35,24,C.muted);
s=newSlide(11);
table(s,[['สถานะ','หลักฐานที่มี','ยังไม่ยืนยัน'],['SOS: Pending','บันทึกใน Room แล้ว','เครื่องอื่นได้รับ'],['SOS: Sent','peer บันทึก revision นั้นแล้ว','เจ้าหน้าที่รับเรื่อง'],['SOS: Synced','Firestore ยืนยัน revision','อีกฝ่ายเปิดอ่าน'],['Nearby: delivered','ผู้รับปลายทางตอบ ACK','อ่านข้อความแล้ว'],['Cloud chat: SYNCED','เซิร์ฟเวอร์ยืนยัน serverAt','ผู้รับปลายทางอ่านแล้ว'],['seen / ยังไม่อ่าน','สถานะบนเครื่องนี้','read receipt ข้ามเครื่อง']],[280,445,425],{y:154,h:470,size:24});
s=newSlide(12,'เรียก SDK โดยตรง ยังไม่มี REST API หรือ Cloud Functions ของแอปเอง');
table(s,[['เครื่องมือ','หน้าที่ในระบบ'],['Nearby Connections / P2P_CLUSTER','ค้นหา เชื่อมต่อ และส่ง payload ใกล้ตัว'],['Room / SQLite / Flow','เก็บข้อมูลและคิวของแต่ละ workspace'],['WorkManager','ซิงก์เมื่อเครือข่ายพร้อมและลองใหม่'],['Credential Manager + Firebase Auth','Google sign-in และจัดการบัญชี'],['Cloud Firestore + Cloud Storage','เอกสาร ห้องแชต และไฟล์แนบ'],['LocationManager / GNSS','พิกัดจากเครื่อง ไม่ใช้ geocoding'],['Android Keystore / ECDSA','เก็บกุญแจและลงลายเซ็นข้อความ']],[560,590],{y:171,h:460,size:24});
s=newSlide(13);
text(s,'สิ่งที่ระบบตรวจ',64,160,535,50,32,C.teal,true);
text(s,'ลายเซ็นและ fingerprint ของต้นทาง\n\nrevision และการรับข้อความซ้ำ\n\nUID เจ้าของข้อมูล Cloud\n\nสมาชิกห้องและชนิดไฟล์',64,236,535,325,29);
text(s,'ขอบเขตที่ต้องอธิบาย',687,160,529,50,32,C.red,true);
text(s,'ชื่อและสถานะผู้ช่วยเหลือระบุเอง\n\nSOS / พิกัดส่งต่อให้ peer\n\nยังไม่มี E2EE สำหรับหลายทอด\n\nยังไม่มี push เมื่อปิดแอป',687,236,529,325,29);
text(s,'การตรวจครั้งนี้เป็นการอ่านระบบจาก source และหลักฐานเดิม ไม่ใช่ penetration test',64,630,1150,43,22,C.muted);
s=newSlide(14);
text(s,'ตรวจความพร้อมของเครื่อง',64,171,655,52,33,C.teal,true);
text(s,'เปิด–ปิด Nearby และดูเครื่องเชื่อมต่อ\n\nตรวจ Bluetooth / Wi-Fi / GPS / สิทธิ์\n\nจำค่าเริ่มต้นตัวกรอง SOS\n\nดูคิวและลองซิงก์อีกครั้ง\n\nทางลัดแจ้งเตือน / แบตเตอรี่ / คู่มือ',64,250,710,346,28);
await img(s,'output/verification/settings-060/settings-network.png',871,143,294,500);
text(s,'การตั้งค่าการแสดงผลใช้ร่วมกันทุกบัญชีบนเครื่องนี้',64,632,770,39,22,C.muted);
s=newSlide(15,'อ่านผลทดสอบตามรุ่นและประเภทหลักฐาน');
text(s,'ผู้ใช้ทดสอบจริง',64,180,350,48,32,C.teal,true);text(s,'เชื่อมต่อสองเครื่อง\nส่งข้อความออฟไลน์\nเปลี่ยนบัญชี Google',64,263,350,190,29);
text(s,'รอบ Auth 0.5.0',474,180,350,48,32,C.teal,true);text(s,'Android tests 13 กรณี\nUnit tests 5 กรณี\nผ่านตามบันทึกรอบนั้น',474,263,350,190,29);
text(s,'รอบ UX 0.6.0',884,180,340,48,32,C.teal,true);text(s,'UI tests 5 กรณี\nLint: 0 errors\n29 warnings',884,263,340,190,29);
text(s,'ยังต้องเก็บหลักฐาน: วิทยุจริงหลายทอด ความทนทานหลายชั่วโมง และไฟล์ระหว่าง Google สองบัญชี',64,527,1140,92,29,C.amber,true);
text(s,'ไม่ได้รันทดสอบแอปใหม่ในรอบทำเอกสารนี้ และไม่บวกผลต่างรุ่นเป็นจำนวนกรณีที่ไม่ซ้ำ',64,649,1140,29,20,C.muted);
s=newSlide(16,'ข้อสังเกตจากโค้ดและงานที่ยังขาด');
text(s,'พื้นที่ข้อมูล',64,172,270,48,32,C.teal,true);text(s,'รับ SOS ใหม่จำกัดที่ 5,000 แถว\nแชตตรงจำกัด 10,000 แถว\nยังไม่มี cleanup ที่ผู้ใช้เรียกได้',400,170,810,134,28);
text(s,'การรอเปลี่ยนบัญชี',64,339,306,84,32,C.teal,true);text(s,'Cloud chat ถือ accountGate ระหว่าง batch\nบาง network operation ไม่มี timeout เฉพาะ\nควรลดช่วง lock และทดสอบเครือข่ายช้า',400,337,810,139,28);
text(s,'ความพร้อมใช้งาน',64,520,308,84,32,C.teal,true);text(s,'เพิ่มแจ้งเตือน การกู้ข้อมูล และ release signing\nเก็บ crash / performance และทดสอบภาคสนาม',400,519,810,110,28);
s=newSlide(17);
text(s,'สาธิตออฟไลน์',64,170,535,49,32,C.teal,true);
text(s,'1  เปิด Nearby และยืนยันรหัส\n2  ส่ง SOS จากเครื่อง A\n3  เครื่อง B แตะ SOS แล้วตอบแชต\n4  ปิดคำขอและดูไอคอนกากบาท',64,250,560,252,29);
text(s,'สาธิตบัญชีและ UX',695,170,521,49,32,C.teal,true);
text(s,'5  แก้โปรไฟล์และดูสถานะปุ่ม\n6  เปิดอินเทอร์เน็ต เปลี่ยน A / B\n7  กลับ A และตรวจประวัติเดิม\n8  เปิดตั้งค่าและปรับตัวกรอง',695,250,521,252,29);
text(s,'งานรอบถัดไป: พื้นที่และคิว แจ้งเตือน และการทดสอบหลายเครื่อง',64,593,1150,70,31,C.teal,true);
await fs.mkdir(BUILD+'/previews',{recursive:true});
for(let i=0;i<slides.length;i++){
 console.log('Render',i+1);
 const image=await p.export({slide:slides[i],format:'png',scale:1});
 await fs.writeFile(BUILD+'/previews/slide-'+String(i+1).padStart(2,'0')+'.png',new Uint8Array(await image.arrayBuffer()));
}
await (await PresentationFile.exportPptx(p)).save(BUILD+'/candidate.pptx');
const {finalizePresentation}=await import(pathToFileURL(SKILL+'/container_tools/artifact_tool_utils.mjs').href);
const result=await finalizePresentation({workspaceDir:WORK,candidatePath:BUILD+'/candidate.pptx',finalPath:OUT+'/SOSAppPro_System_Schema_0.6.0.pptx',pythonExecutable:PYTHON,
 integrityValidatorPath:SKILL+'/container_tools/inspect_presentation_package_integrity.py',layoutValidatorPath:SKILL+'/container_tools/inspect_presentation_layout_geometry.py',
 layoutArgs:['--expected-slide-size-emu','12192000,6858000','--validate-heading-fit',...([2,12,13].flatMap(n=>['--require-native-table-slide',String(n)]))],requiredNativeTableOwnerSlides:[2,12,13],
 fontPolicy:{basis:'design',families:[FONT]},verifyArtifactToolImport:true,receiptPath:BUILD+'/validation.json'});
console.log(JSON.stringify(result));

