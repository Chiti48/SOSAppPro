from pathlib import Path
import json, re, html

ROOT=Path('C:/Users/gtsgr/SOSAppPro')
BASE=ROOT/'output/schema-datadic'
OUT=BASE/'deliverables'
SCHEMA=json.loads((ROOT/'app/schemas/com.sosapppro.data.SosDatabase/3.json').read_text(encoding='utf-8'))['database']
ENT={e['tableName']:e for e in SCHEMA['entities']}
PURPOSE={
 'users':'โปรไฟล์เจ้าของ workspace ปัจจุบัน หนึ่งแถวที่ slot = 1',
 'messages':'คำขอ SOS ของตนเองและที่รับจากเครื่องอื่น พร้อม revision และสถานะ ACK',
 'outbox':'คิวซิงก์โปรไฟล์และ SOS ไป Cloud เก็บ revision ล่าสุดต่อรายการ',
 'peer_receipts':'หลักฐาน ACK ของแต่ละ peer ต่อ SOS และ revision',
 'chat_rooms':'ห้องแชต Cloud ที่เก็บในเครื่อง แยกด้วย accountUid',
 'chat_messages':'ข้อความและไฟล์แนบ Cloud พร้อมสถานะคิวส่งในแถวเดียว',
 'direct_rooms':'ห้องแชตออฟไลน์ ระบุคู่สนทนาด้วย nodeId',
 'direct_messages':'ข้อความแชตออฟไลน์ พร้อมข้อมูลลงลายเซ็นและสถานะส่งถึง',
}
COMMON={
 'slot':'ตำแหน่งโปรไฟล์ในฐานข้อมูล แอปใช้ค่า 1',
 'localUuid':'UUID ของโปรไฟล์/อุปกรณ์ภายใน workspace',
 'nodeId':'SHA-256 fingerprint ของ public key ใช้ระบุตัวตนเครือข่าย',
 'displayName':'ชื่อที่แสดง 1–40 ตัวอักษร; เป็นค่าว่างเมื่อซ่อนโปรไฟล์',
 'cloudUid':'Firebase UID ที่ผูกกับโปรไฟล์; NULL เมื่อยังไม่ผูกบัญชี',
 'revision':'หมายเลขรุ่นของข้อมูล',
 'syncedRevision':'revision ของโปรไฟล์ที่ Cloud ยืนยันแล้ว',
 'rescuer':'ผู้ใช้ระบุว่าพร้อมช่วยเหลือ ไม่ใช่สถานะยืนยันเจ้าหน้าที่',
 'deleted':'เครื่องหมายซ่อน/ลบแบบ tombstone โดยยังเก็บแถวไว้',
 'createdAt':'เวลาสร้างจากต้นทาง หน่วย epoch milliseconds',
 'updatedAt':'เวลาแก้ไขล่าสุด หน่วย epoch milliseconds',
 'originNodeId':'nodeId ของผู้สร้าง SOS ที่ลงลายเซ็น',
 'mine':'true เมื่อเป็นข้อความของเจ้าของ workspace นี้',
 'active':'true เมื่อคำขอ SOS ยังเปิดอยู่',
 'expiresAt':'เวลาหมดอายุสำหรับการส่งต่อ หน่วย epoch milliseconds',
 'hops':'จำนวนทอดที่เหลือสำหรับการส่งต่อ SOS (0–8)',
 'peerAckRevision':'revision ที่ peer ยืนยันการบันทึกแล้ว',
 'cloudAckRevision':'revision ที่ Cloud ยืนยันการบันทึกแล้ว',
 'key':'คีย์คิว: USER:{localUuid} หรือ MESSAGE:{messageId}',
 'type':'ชนิดรายการ USER หรือ MESSAGE',
 'entityId':'อ้าง users.localUuid เมื่อ USER หรือ messages.id เมื่อ MESSAGE',
 'attempts':'จำนวนครั้งที่บันทึกความล้มเหลวของการซิงก์ เริ่มที่ 0',
 'errorCode':'รหัสปัญหาล่าสุด เช่น NETWORK, AUTH_REQUIRED; NULL เมื่อไม่มี',
 'messageId':'id ของ SOS ที่ peer ยืนยัน',
 'peerId':'รหัส peer ที่ตอบ ACK ใน transport ไม่ใช่ Firebase UID',
 'receivedAt':'เวลาที่เครื่องนี้บันทึกการรับ หน่วย epoch milliseconds',
 'accountUid':'Firebase UID ที่เป็นเจ้าของสำเนาข้อมูลในเครื่อง',
 'title':'ชื่อห้องแชต',
 'ownerUid':'Firebase UID ของผู้สร้างห้อง',
 'memberCount':'จำนวนสมาชิกห้อง Cloud (1–2)',
 'roomId':'id ของห้อง Cloud ภายใต้ accountUid เดียวกัน',
 'senderUid':'Firebase UID ของผู้ส่งข้อความ',
 'senderName':'ชื่อผู้ส่ง ณ เวลาส่งข้อความ',
 'text':'ข้อความแชต ไม่เกิน 2,000 ตัวอักษร; Cloud อาจว่างเมื่อแนบไฟล์',
 'serverAt':'เวลาเซิร์ฟเวอร์แปลงเป็น epoch milliseconds; 0 เมื่อยังไม่ยืนยัน',
 'fileName':'ชื่อไฟล์แนบ; ค่าว่างเมื่อไม่มีไฟล์',
 'mime':'MIME type ของไฟล์; ค่าว่างเมื่อไม่มีไฟล์',
 'bytes':'ขนาดไฟล์หน่วย byte; 0 เมื่อไม่มีไฟล์',
 'localPath':'ที่อยู่ไฟล์ภายในเครื่อง; ค่าว่างเมื่อไม่มีสำเนาไฟล์',
 'storagePath':'ที่อยู่ object ใน Cloud Storage; ค่าว่างเมื่อไม่มีไฟล์',
 'error':'ข้อความปัญหาการส่งสำหรับแสดงใน UI; ค่าว่างเมื่อไม่มี',
 'seen':'สถานะเปิดอ่านบนเครื่องนี้ ไม่ใช่ read receipt ข้ามเครื่อง',
 'name':'ชื่อที่แสดงของคู่สนทนา',
 'peerNodeId':'nodeId คู่สนทนา อ้าง direct_rooms.nodeId ในเชิงตรรกะ',
 'delivered':'ข้อความขาออกเป็น true เมื่อ ACK ตรง digest; ขาเข้าตั้ง true เมื่อรับ',
}
SPEC={
 ('messages','id'):'UUID ของคำขอ SOS เดิม ใช้ร่วมกันทุก revision',
 ('messages','payload'):'JSON ของ SignedSos: body + publicKey + signature รวมข้อความและพิกัด',
 ('outbox','state'):'PENDING = รอส่ง/ลองใหม่; BLOCKED = ต้องแก้เงื่อนไขก่อนส่ง',
 ('peer_receipts','revision'):'revision ของ SOS ที่ ACK อ้างถึง อาจเก่ากว่าแถว messages ปัจจุบัน',
 ('chat_rooms','id'):'UUID ห้อง Cloud ตรงกับ Firestore document ID',
 ('chat_rooms','createdAt'):'เวลาสร้างห้องจากเซิร์ฟเวอร์ แปลงเป็น epoch milliseconds',
 ('chat_messages','id'):'UUID ข้อความ Cloud ใช้เดิมเมื่อลองส่งซ้ำ',
 ('chat_messages','state'):'PENDING / SYNCED / FAILED',
 ('direct_rooms','nodeId'):'fingerprint ของคู่สนทนา เป็นคีย์ห้องแชตออฟไลน์',
 ('direct_messages','id'):'UUID ของ MESSAGE packet ใช้กันข้อความซ้ำ',
 ('direct_messages','text'):'ข้อความแชต 1–2,000 ตัวอักษร',
 ('direct_messages','receivedAt'):'เวลาบันทึกในเครื่อง; ขาออกใช้ createdAt ขาเข้าใช้เวลารับ',
 ('direct_messages','payload'):'JSON ของ DirectPacket ที่ลงลายเซ็น: kind + body + publicKey + signature',
}
DEFAULT={
 'users':{'slot':'1','cloudUid':'null','revision':'1','syncedRevision':'0','rescuer':'false','deleted':'false'},
 'messages':{'peerAckRevision':'0','cloudAckRevision':'0'},
 'outbox':{'state':'PENDING','attempts':'0','errorCode':'null'},
 'chat_messages':{'serverAt':'0','fileName':'""','mime':'""','bytes':'0','localPath':'""','storagePath':'""','state':'PENDING','error':'""','seen':'true'},
 'direct_messages':{'delivered':'false','seen':'true'},
}
LREF={('outbox','entityId'),('peer_receipts','messageId'),('chat_messages','accountUid'),('chat_messages','roomId'),('direct_messages','peerNodeId')}
BOOL={'rescuer','deleted','mine','active','seen','delivered'}
INT={'slot','attempts','hops','memberCount'}

def desc(t,f): return SPEC.get((t,f),COMMON.get(f,''))
def kt(f):
 n=f['columnName']; typ='String' if f['affinity']=='TEXT' else ('Boolean' if n in BOOL else 'Int' if n in INT else 'Long')
 return typ+('?' if not f.get('notNull') else '')
def rows(t):
 e=ENT[t]; pk=e['primaryKey']['columnNames']; result=[]
 for f in e['fields']:
  n=f['columnName']; d=desc(t,n); assert d,(t,n)
  key=('PK' if n in pk else '')+(' / LREF' if (t,n) in LREF else '')
  result.append([n,kt(f)+' / '+f['affinity'],'ไม่' if f.get('notNull') else 'ได้',key.strip(' /') or '-',DEFAULT.get(t,{}).get(n,'ต้องระบุ'),d])
 return result

# Firestore document fields; path identifiers are not invented stored fields.
CLOUD=[
 {'name':'devices','path':'users/{uid}/devices/{localUuid}','purpose':'โปรไฟล์อุปกรณ์ที่เจ้าของซิงก์ขึ้น Cloud','fields':[
 ('localUuid','string','UUID ต้องตรง document ID'),('ownerUid','string','Firebase UID ต้องตรง uid ใน path'),('nodeId','string','fingerprint ของ public key 64 ตัวอักษร hex'),('displayName','string','ชื่อไม่เกิน 40 ตัวอักษร; ว่างเมื่อ deleted'),('rescuer','boolean','สถานะพร้อมช่วยเหลือที่ผู้ใช้ระบุ'),('deleted','boolean','tombstone โปรไฟล์'),('revision','integer','รุ่นข้อมูล 1–1,000,000'),('createdAt','integer','เวลาสร้าง epoch milliseconds'),('updatedAt','integer','เวลาแก้ไข epoch milliseconds'),('serverUpdatedAt','timestamp','เวลาที่เซิร์ฟเวอร์บันทึก ใช้ serverTimestamp') ]},
 {'name':'SOS messages','path':'users/{uid}/devices/{localUuid}/messages/{id}','purpose':'สำเนา SOS ของเจ้าของบัญชี','fields':[
 ('id','string','UUID ต้องตรง document ID'),('localUuid','string','UUID ต้องตรงอุปกรณ์ใน path'),('ownerUid','string','UID ต้องตรงเจ้าของใน path'),('nodeId','string','ตัวตนผู้สร้าง SOS ต้องตรง devices.nodeId'),('payload','string','SignedSos JSON; rules จำกัดความยาวไม่เกิน 12,000'),('revision','integer','รุ่นข้อมูล 1–1,000,000'),('active','boolean','คำขอยังเปิดอยู่'),('deleted','boolean','tombstone; ถ้า true ต้อง active=false'),('createdAt','integer','เวลาสร้าง epoch milliseconds'),('updatedAt','integer','เวลาแก้ไข epoch milliseconds'),('serverUpdatedAt','timestamp','เวลาบันทึกจากเซิร์ฟเวอร์') ]},
 {'name':'conversations','path':'conversations/{roomId}','purpose':'ห้อง Cloud สำหรับสมาชิก 1–2 บัญชี','fields':[
 ('ownerUid','string','Firebase UID ของเจ้าของห้อง'),('memberUids','array<string>','สมาชิก 1–2 UID ไม่ซ้ำ; ตัวแรกเป็น ownerUid'),('title','string','ชื่อห้อง 1–60 ตัวอักษร'),('createdAt','timestamp','เวลาสร้างจากเซิร์ฟเวอร์') ]},
 {'name':'Cloud chat messages','path':'conversations/{roomId}/messages/{messageId}','purpose':'ข้อความ Cloud ที่แก้ไข/ลบไม่ได้หลังสร้างตาม rules','fields':[
 ('senderUid','string','UID ผู้ส่ง ต้องเป็นสมาชิกห้อง'),('senderName','string','ชื่อผู้ส่ง 1–40 ตัวอักษร'),('text','string','ข้อความไม่เกิน 2,000; ว่างได้เมื่อมีไฟล์'),('createdAt','integer','เวลาจากผู้ส่ง epoch milliseconds'),('serverAt','timestamp','เวลาบันทึกจากเซิร์ฟเวอร์'),('fileName','string','ชื่อไฟล์ไม่เกิน 120; ว่างเมื่อไม่มีไฟล์'),('mime','string','image/jpeg, image/png, image/webp, application/pdf, text/plain หรือว่างเมื่อไม่มีไฟล์'),('bytes','integer','ไฟล์ 1–10,485,760 bytes; 0 เมื่อไม่มีไฟล์'),('storagePath','string','chat/{roomId}/{senderUid}/{messageId}; ว่างเมื่อไม่มีไฟล์') ]},
]

def svg_text(x,y,s,size=19,fill='#173746',weight='normal'):
 return f'<text x="{x}" y="{y}" font-size="{size}" fill="{fill}" font-weight="{weight}">{html.escape(s)}</text>'
def box(t,x,y,w=430):
 fields=ENT[t]['fields']; h=56+len(fields)*27
 result=f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="8" fill="white" stroke="#88aaa9"/>'
 result+=f'<path d="M{x+8},{y}H{x+w-8}Q{x+w},{y} {x+w},{y+8}V{y+45}H{x}V{y+8}Q{x},{y} {x+8},{y}" fill="#087f79"/>'
 result+=svg_text(x+18,y+30,t,24,'white','bold')
 pk=ENT[t]['primaryKey']['columnNames']
 for i,f in enumerate(fields):
  n=f['columnName']; tag='PK' if n in pk else 'REF' if (t,n) in LREF else ''
  result+=svg_text(x+15,y+72+i*27,tag,15,'#087f79','bold')
  result+=svg_text(x+58,y+72+i*27,n,19)
  result+=svg_text(x+w-105,y+72+i*27,f['affinity']+(' ?' if not f.get('notNull') else ''),15,'#55727f')
 return result,h
def header(title,sub):
 return svg_text(35,46,title,29,weight='bold')+svg_text(35,80,sub,19,'#55727f')
def path(d): return f'<path d="{d}" fill="none" stroke="#087f79" stroke-width="2" stroke-dasharray="7 5" marker-end="url(#arrow)"/>'
def doc(content,w,h):
 return f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}"><defs><marker id="arrow" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse"><path d="M0 0L10 5L0 10" fill="none" stroke="#087f79"/></marker></defs><rect width="100%" height="100%" fill="#f7faf9"/><g font-family="Leelawadee UI, Tahoma, sans-serif">{content}</g></svg>'

g1=header('Room ER Diagram | โปรไฟล์และ SOS','Logical relations • PK = Primary key • REF = logical reference • เส้นประไม่ใช่ Foreign Key constraint')
for t,x,y in [('users',35,120),('messages',1035,120),('outbox',35,530),('peer_receipts',1035,610)]: g1+=box(t,x,y)[0]
g1+=path('M465 225 H1035')+svg_text(535,206,'1 : N  เฉพาะ SOS ของตนเอง',20)+svg_text(535,251,'users.nodeId = originNodeId, mine=true',17)
g1+=path('M250 473 V530')+svg_text(275,509,'1 : 0..1  USER queue',17)
g1+=path('M1035 365 H775 V590 H465')+svg_text(500,569,'1 : 0..1  MESSAGE queue',18)
g1+=path('M1250 527 V610')+svg_text(1270,573,'1 : N',18)
g1+=svg_text(510,658,'outbox.entityId อ้าง localUuid หรือ message id',20)
g1+=svg_text(510,693,'peer_receipts อ้าง id และบันทึก revision ของ ACK',20)
g1+=svg_text(35,818,'users มีหนึ่งแถวต่อ workspace • SOS ที่รับมาไม่จำเป็นต้องมีผู้ส่งเป็นแถวใน users',19,'#55727f')
SVG1=doc(g1,1510,850)

g2=header('Room ER Diagram | แชต Cloud และแชตออฟไลน์','ความสัมพันธ์ที่แอปดูแล • ไม่มี FOREIGN KEY ใน DDL • ห้องแชตสองช่องทางแยกกัน')
for t,x,y in [('chat_rooms',35,120),('chat_messages',1035,120),('direct_rooms',35,560),('direct_messages',1035,665)]: g2+=box(t,x,y)[0]
g2+=path('M465 220 H1035')+svg_text(535,197,'1 : N  Cloud chat',21)+svg_text(525,260,'accountUid + id',20)+svg_text(525,294,'= accountUid + roomId',20)
g2+=path('M465 636 H765 V770 H1035')+svg_text(525,685,'1 : N  Nearby chat',21)+svg_text(525,818,'nodeId = peerNodeId',20)
g2+=svg_text(35,980,'ข้อความแต่ละแถวเก็บสถานะคิวส่งด้วย • seen เป็นสถานะเปิดอ่านเฉพาะเครื่องนี้',20,'#55727f')
SVG2=doc(g2,1510,1015)

def cbox(title,lines,x,y,w=625):
 h=65+len(lines)*29
 b=f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="8" fill="white" stroke="#88aaa9"/>'
 b+=svg_text(x+18,y+32,title,24,'#087f79','bold')
 for i,line in enumerate(lines): b+=svg_text(x+18,y+70+i*29,line,19)
 return b
g3=header('Firebase Document Schema','Document paths และความสัมพันธ์เชิงตรรกะ • Firebase Auth UID เป็นตัวตนภายนอก Room')
g3+=cbox('devices/{localUuid}',['users/{uid}/devices/{localUuid}','ownerUid, localUuid, nodeId, displayName','rescuer, deleted, revision','createdAt, updatedAt, serverUpdatedAt'],35,125)
g3+=cbox('conversations/{roomId}',['ownerUid, memberUids [1–2 UIDs]','title, createdAt'],840,125)
g3+=cbox('messages/{id} [SOS]',['users/{uid}/devices/{localUuid}/messages/{id}','id, ownerUid, localUuid, nodeId, payload','revision, active, deleted','createdAt, updatedAt, serverUpdatedAt'],35,470)
g3+=cbox('messages/{messageId} [Cloud chat]',['conversations/{roomId}/messages/{messageId}','senderUid, senderName, text','createdAt, serverAt','fileName, mime, bytes, storagePath'],840,470)
g3+=path('M347 306 V470')+svg_text(370,409,'1 : N  subcollection',19)
g3+=path('M1152 248 V470')+svg_text(1175,409,'1 : N  subcollection',19)
g3+=cbox('Cloud Storage object',['chat/{roomId}/{senderUid}/{messageId}','binary file + contentType + size'],840,845)
g3+=path('M1152 651 V845')+svg_text(1175,775,'0..1 file / message',18)
g3+=svg_text(35,914,'users/{uid} เป็น parent path',22,'#55727f')+svg_text(35,950,'ไม่ได้เพิ่มเอกสารผู้ใช้หรือตารางสมาชิกที่ไม่มีในโค้ด',20,'#55727f')
SVG3=doc(g3,1510,1020)
for name,svg in [('ER_Room_SOS.svg',SVG1),('ER_Room_Chat.svg',SVG2),('Schema_Firebase.svg',SVG3)]: (OUT/name).write_text(svg,encoding='utf-8')

REL=[
 ['users → messages','1 : N (เฉพาะ mine=true)','users.nodeId = messages.originNodeId','SOS ที่รับมาไม่ต้องมีผู้ส่งใน users'],
 ['users → outbox','1 : 0..1','type=USER; entityId=localUuid','คีย์ USER:{localUuid} เก็บ revision ล่าสุด'],
 ['messages → outbox','1 : 0..1','type=MESSAGE; entityId=id','เฉพาะข้อมูลของตนที่รอ Cloud'],
 ['messages → peer_receipts','1 : N','messages.id = messageId','revision เป็นรุ่นที่ ACK อ้างถึง ไม่ใช่ FK คู่ id+revision'],
 ['chat_rooms → chat_messages','1 : N','accountUid + id = accountUid + roomId','ใช้ accountUid เป็นขอบเขตสำเนาในเครื่อง'],
 ['direct_rooms → direct_messages','1 : N','nodeId = peerNodeId','คู่สนทนาผูกกับ public-key fingerprint'],
]

def mdtable(headers,values):
 return '| '+' | '.join(headers)+' |\n| '+' | '.join('---' for _ in headers)+' |\n'+''.join('| '+' | '.join(str(v).replace('|','/').replace('\n',' ') for v in row)+' |\n' for row in values)
def htable(headers,values):
 return '<table><thead><tr>'+''.join('<th>'+html.escape(x)+'</th>' for x in headers)+'</tr></thead><tbody>'+''.join('<tr>'+''.join('<td>'+html.escape(str(v))+'</td>' for v in row)+'</tr>' for row in values)+'</tbody></table>'

note='อ้างอิงโค้ดแอป 0.6.0 / Room schema 3 ณ 9 ตุลาคม 2026 ฐานข้อมูลแยกต่อ workspace ของบัญชี PK คือคีย์จริง; LREF คือการอ้างอิงที่โค้ดดูแล ไม่ใช่ FK constraint ค่า Default ใน Data Dictionary เป็น Kotlin constructor default ไม่ใช่ SQL DEFAULT Boolean เก็บเป็น INTEGER (0/1) และ Long เวลาเก็บเป็น epoch milliseconds เว้นแต่ระบุเป็นอย่างอื่น'
heads=['Field','Kotlin / SQLite','NULL','Key','Default ในแอป','ความหมาย']
md=['# SOSAppPro: ER Diagram, Schema & Data Dictionary\n\n',note+'\n\n','## ER Diagram\n\n','![โปรไฟล์และ SOS](ER_Room_SOS.svg)\n\n![แชต](ER_Room_Chat.svg)\n\n![Firebase](Schema_Firebase.svg)\n\n','## ความสัมพันธ์\n\n',mdtable(['ตาราง','Cardinality','เงื่อนไข','หมายเหตุ'],REL)]
sections=[]
for t,e in ENT.items():
 pk=' + '.join(e['primaryKey']['columnNames'])
 ix='; '.join(', '.join(x['columnNames']) for x in e.get('indices',[])) or 'ไม่มี index เพิ่มนอกเหนือจาก PK'
 meta=f'PK: {pk} | Index: {ix}'
 md+=['\n## '+t+'\n\n',PURPOSE[t]+'\n\n',meta+'\n\n',mdtable(heads,rows(t))]
 sections.append({'kind':'room','title':t,'subtitle':PURPOSE[t],'meta':meta,'headers':heads,'rows':rows(t)})
for c in CLOUD:
 values=[[f,typ,'ต้องมี',d] for f,typ,d in c['fields']]
 md+=['\n## Firestore: '+c['name']+'\n\n','`'+c['path']+'`\n\n',c['purpose']+'\n\n',mdtable(['Field','Firestore type','Required','ความหมาย'],values)]
 sections.append({'kind':'cloud','title':c['name'],'subtitle':c['purpose'],'meta':c['path'],'headers':['Field','Firestore type','Required','ความหมาย'],'rows':values})
storage=[['roomId','path segment','UUID ห้อง conversations'],['senderUid','path segment','UID ผู้อัปโหลดและผู้ส่ง'],['messageId','path segment','UUID ข้อความ Cloud'],['size','object metadata','ขนาด 1–10,485,760 bytes'],['contentType','object metadata','image/jpeg, image/png, image/webp, application/pdf, text/plain']]
md+=['\n## Cloud Storage\n\n','Path: `chat/{roomId}/{senderUid}/{messageId}`\n\n',mdtable(['ชื่อ','ชนิด','ความหมาย'],storage),'\n## หมายเหตุ Schema\n\n','- Firestore document ID เป็นส่วนของ path; roomId/messageId ของแชตไม่ได้ถูกเพิ่มเป็น field ในเอกสารโดยอัตโนมัติ\n- Timestamp ของ Firestore ต่างจาก Long เวลาใน Room: listener แปลงเป็น milliseconds ก่อนเก็บในเครื่อง\n- memberUids เป็น array ใน conversations ไม่มีตาราง conversation_members ในโค้ดปัจจุบัน\n- payload ของ SOS เก็บข้อความ ชื่อผู้ส่ง พิกัด และลายเซ็นใน JSON ไม่ใช่คอลัมน์แยกใน messages\n- ไม่กำหนด VARCHAR(n) ใน SQLite; ข้อจำกัดความยาวตรวจที่โค้ดหรือ Firebase rules\n']
sources=['app/schemas/com.sosapppro.data.SosDatabase/3.json','app/src/main/java/com/sosapppro/data/Database.kt','app/src/main/java/com/sosapppro/chat/ChatDatabase.kt','app/src/main/java/com/sosapppro/chat/DirectDatabase.kt','app/src/main/java/com/sosapppro/cloud/CloudBackend.kt','app/src/main/java/com/sosapppro/chat/ChatService.kt','firestore.rules','storage.rules']
md+=['\n## แหล่งอ้างอิง\n\n']+['- `'+s+'`\n' for s in sources]
(OUT/'SOSAppPro_Data_Dictionary.md').write_text(''.join(md),encoding='utf-8')

css='''@page{size:A4 landscape;margin:14mm}*{box-sizing:border-box}body{font-family:"Leelawadee UI",Tahoma,sans-serif;background:#edf3f4;color:#173746;margin:0;line-height:1.5}main{max-width:1150px;margin:32px auto;background:white;padding:42px}h1{font-size:30px;margin:0 0 12px}h2{font-size:24px;color:#087f79;margin:0 0 8px}p{margin:8px 0 16px}small{color:#55727f}section{margin-top:40px}table{border-collapse:collapse;width:100%;font-size:13px}th{text-align:left;background:#087f79;color:white;padding:10px}td{border:1px solid #cbdcdd;padding:8px;vertical-align:top}td:first-child{font-family:Consolas,monospace}tr:nth-child(even){background:#f1f7f6}svg{display:block;width:100%;height:auto}code{background:#edf5f4;padding:3px 6px;overflow-wrap:anywhere}.note{background:#e8f5f2;padding:18px;border-left:4px solid #087f79}.meta{font-size:13px;overflow-wrap:anywhere}.toolbar{margin:16px 0}button{background:#087f79;color:white;border:0;padding:11px 20px;border-radius:6px;cursor:pointer;font:inherit}@media print{body{background:white}main{margin:0;padding:0;max-width:none}.toolbar{display:none}section{break-before:page;margin:0}table{font-size:10px}td,th{padding:6px}thead{display:table-header-group}tr{break-inside:avoid}h2{font-size:20px}svg{max-height:165mm}p{font-size:11px}.note{font-size:11px}}'''
body='<h1>SOSAppPro | Schema & Data Dictionary</h1><p class="note">'+html.escape(note)+'</p><div class="toolbar"><button onclick="window.print()">พิมพ์ / บันทึก PDF</button></div>'
body+='<section><h2>ER Diagram: โปรไฟล์และ SOS</h2>'+SVG1+'</section><section><h2>ER Diagram: แชต</h2>'+SVG2+'</section><section><h2>Firebase Schema</h2>'+SVG3+'</section>'
body+='<section><h2>ความสัมพันธ์ระหว่างตาราง</h2>'+htable(['ตาราง','Cardinality','เงื่อนไข','หมายเหตุ'],REL)+'</section>'
for s in sections: body+='<section><h2>'+html.escape(s['title'])+'</h2><p>'+html.escape(s['subtitle'])+'</p><p class="meta"><code>'+html.escape(s['meta'])+'</code></p>'+htable(s['headers'],s['rows'])+'</section>'
body+='<section><h2>Cloud Storage</h2><p><code>chat/{roomId}/{senderUid}/{messageId}</code></p>'+htable(['ชื่อ','ชนิด','ความหมาย'],storage)+'<p class="note">Firestore IDs อยู่ใน path; memberUids เป็น array; payload ของ SOS เป็น SignedSos JSON ไม่มีการสร้างตารางสมาชิกหรือ Foreign Key เพิ่มจากโค้ดจริง</p><h2>แหล่งอ้างอิง</h2><p class="meta">'+'<br>'.join(sources)+'</p></section>'
(OUT/'SOSAppPro_Schema_Datadic.html').write_text('<!doctype html><html lang="th"><head><meta charset="utf-8"><title>SOSAppPro Schema & Data Dictionary</title><style>'+css+'</style></head><body><main>'+body+'</main></body></html>',encoding='utf-8')
(BASE/'.build/data.json').write_text(json.dumps({'note':note,'sections':sections,'relations':REL,'storage':storage,'sources':sources},ensure_ascii=False,indent=2),encoding='utf-8')
ddl=['-- SOSAppPro Room schema 3: application tables and explicit indexes only.\n-- No foreign keys or SQL DEFAULT clauses are added.\n']
for t,e in ENT.items():
 ddl.append(e['createSql'].replace('${TABLE_NAME}',t)+';\n')
 ddl += [ix['createSql'].replace('${TABLE_NAME}',t)+';\n' for ix in e.get('indices',[])]
(OUT/'Room_Schema_v3.sql').write_text('\n'.join(ddl),encoding='utf-8')
print('Created 8 Room tables /',sum(len(e['fields']) for e in ENT.values()),'fields, 4 Firestore schemas, 3 diagrams')
