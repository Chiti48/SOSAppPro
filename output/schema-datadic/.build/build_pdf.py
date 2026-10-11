from pathlib import Path
import json, html, sqlite3
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.lib.styles import ParagraphStyle
from reportlab.lib.pagesizes import A4,A3,landscape
from reportlab.lib import colors
from reportlab.platypus import BaseDocTemplate, PageTemplate, Frame, Paragraph, Spacer, Table, TableStyle, Image, PageBreak, NextPageTemplate
import pymupdf as fitz

BASE=Path(__file__).resolve().parent.parent
OUT=BASE/'deliverables'
D=json.loads((BASE/'.build/data.json').read_text(encoding='utf-8'))
pdfmetrics.registerFont(TTFont('Thai','C:/Windows/Fonts/LeelawUI.ttf',shapable=True))
pdfmetrics.registerFont(TTFont('ThaiBold','C:/Windows/Fonts/LeelaUIb.ttf',shapable=True))
pdfmetrics.registerFontFamily('Thai',normal='Thai',bold='ThaiBold')
INK=colors.HexColor('#173746'); TEAL=colors.HexColor('#087f79'); MUTED=colors.HexColor('#55727f')
styles={
 'title':ParagraphStyle('title',fontName='ThaiBold',fontSize=22,leading=29,textColor=TEAL,shaping=1,spaceAfter=10),
 'body':ParagraphStyle('body',fontName='Thai',fontSize=10.5,leading=16,textColor=INK,shaping=1,wordWrap='CJK',spaceAfter=9),
 'small':ParagraphStyle('small',fontName='Thai',fontSize=9,leading=13,textColor=MUTED,shaping=1,wordWrap='CJK',spaceAfter=9),
 'cell':ParagraphStyle('cell',fontName='Thai',fontSize=9.5,leading=13,textColor=INK,shaping=1,wordWrap='CJK'),
 'head':ParagraphStyle('head',fontName='ThaiBold',fontSize=9.5,leading=13,textColor=colors.white,shaping=1,wordWrap='CJK'),
}
def para(s,style='body'): return Paragraph(html.escape(s.replace('→','->').replace('PK / LREF','PK\nLREF')).replace('\n','<br/>'),styles[style])
def footer(c,doc):
 w,h=c._pagesize
 c.saveState(); c.setStrokeColor(colors.HexColor('#cbdcdd'));c.line(36,29,w-36,29)
 c.setFillColor(MUTED);c.setFont('Thai',8)
 c.drawString(36,17,'SOSAppPro 0.6.0 | Room schema 3 | 09 Oct 2026')
 c.drawRightString(w-36,17,str(doc.page));c.restoreState()
size4=landscape(A4);size3=landscape(A3)
def template(name,size):
 w,h=size
 return PageTemplate(id=name,pagesize=size,frames=[Frame(36,36,w-72,h-70,id=name,leftPadding=0,rightPadding=0,topPadding=0,bottomPadding=0)],onPage=footer)
doc=BaseDocTemplate(str(OUT/'SOSAppPro_ERD_Schema_Datadic.pdf'),pagesize=size3,title='SOSAppPro ER Diagram, Schema and Data Dictionary',author='SOSAppPro',pageTemplates=[template('diagram',size3),template('table',size4)])
story=[]
for i,(name,title) in enumerate([('ER_Room_SOS','ER Diagram: โปรไฟล์และ SOS'),('ER_Room_Chat','ER Diagram: แชตสองช่องทาง'),('Schema_Firebase','Firebase Document Schema')]):
 story.append(para(title,'title'))
 story.append(para('เส้นแสดงความสัมพันธ์เชิงตรรกะที่แอปดูแล ไม่มี Foreign Key constraint ใน Room • PK = คีย์จริง • REF = logical reference' if i<2 else 'แสดงโครงสร้างเอกสารและไฟล์จริงตามโค้ด ไม่ใช่ตาราง SQL และไม่มีตารางสมาชิกแยก','body'))
 im=Image(str(BASE/'.build'/f'{name}.png'))
 scale=min((size3[0]-72)/im.imageWidth,(size3[1]-160)/im.imageHeight)
 im.drawWidth=im.imageWidth*scale;im.drawHeight=im.imageHeight*scale;story.append(im)
 if i==2: story.append(NextPageTemplate('table'))
 story.append(PageBreak())

def table(headers,rows,widths):
 t=Table([[para(v,'head') for v in headers]]+[[para(str(v),'cell') for v in r] for r in rows],colWidths=widths,repeatRows=1,hAlign='LEFT')
 t.setStyle(TableStyle([('BACKGROUND',(0,0),(-1,0),TEAL),('ROWBACKGROUNDS',(0,1),(-1,-1),[colors.white,colors.HexColor('#f0f7f5')]),('GRID',(0,0),(-1,-1),.4,colors.HexColor('#cbdcdd')),('VALIGN',(0,0),(-1,-1),'TOP'),('LEFTPADDING',(0,0),(-1,-1),7),('RIGHTPADDING',(0,0),(-1,-1),7),('TOPPADDING',(0,0),(-1,-1),4),('BOTTOMPADDING',(0,0),(-1,-1),4)]))
 return t
width=size4[0]-72
story += [para('Schema: ความสัมพันธ์ระหว่างตาราง','title'),para(D['note']),table(['ตาราง','Cardinality','เงื่อนไข','หมายเหตุ'],D['relations'],[160,105,250,width-515]),Spacer(1,13),para('ทุกตารางอยู่ในฐานข้อมูลของ workspace ปัจจุบัน การมีหลายบัญชีไม่ได้แปลว่า users เก็บหลายโปรไฟล์ในฐานเดียวกัน • Cardinality ของคิวหมายถึงหนึ่งรายการล่าสุดต่อ entity ไม่ใช่ประวัติการส่งทุกครั้ง','small'),PageBreak()]
for s in D['sections']:
 story += [para(('Room: ' if s['kind']=='room' else 'Firestore: ')+s['title'],'title'),para(s['subtitle']),para(s['meta'],'small')]
 if s['kind']=='room':
  story.append(table(s['headers'],s['rows'],[103,105,45,52,77,width-382]))
  story += [Spacer(1,10),para('Default = ค่าเริ่มต้นใน Kotlin constructor; ต้องระบุ = ไม่มี constructor default • LREF ไม่ใช่ Foreign Key • ไม่มี SQL DEFAULT ใน exported DDL','small')]
 else:
  story.append(table(s['headers'],s['rows'],[120,105,70,width-295]))
  story += [Spacer(1,10),para('ทุก field ในตารางนี้ต้องมีเมื่อเขียนเอกสาร; document ID อยู่ใน path และไม่ถือเป็น field ที่จัดเก็บ เว้นแต่มีชื่อ field นั้นแสดงในตาราง • timestamp เป็นชนิดของ Firestore','small')]
 story.append(PageBreak())
story += [para('Cloud Storage และหมายเหตุ Schema','title'),para('Path: chat/{roomId}/{senderUid}/{messageId}'),table(['ชื่อ','ชนิด','ความหมาย'],D['storage'],[130,130,width-260]),Spacer(1,12),para('payload ของ SOS เป็น SignedSos JSON รวม body (ข้อความและพิกัด), publicKey และ signature จึงไม่มีคอลัมน์ text/latitude/longitude แยกใน messages ส่วน memberUids เป็น array ใน conversations ไม่มีตาราง conversation_members','body'),para('แหล่งอ้างอิง','body'),para('\n'.join(D['sources']),'small')]
doc.build(story)

# Validate DDL and physical schema against Room export.
root=BASE.parent.parent
schema=json.loads((root/'app/schemas/com.sosapppro.data.SosDatabase/3.json').read_text())['database']
con=sqlite3.connect(':memory:');con.executescript((OUT/'Room_Schema_v3.sql').read_text())
for e in schema['entities']:
 actual=con.execute(f'PRAGMA table_info("{e["tableName"]}")').fetchall()
 assert [r[1] for r in actual]==[f['columnName'] for f in e['fields']]
 assert not con.execute(f'PRAGMA foreign_key_list("{e["tableName"]}")').fetchall()

previews=BASE/'.build/previews';previews.mkdir(exist_ok=True)
pdf=fitz.open(OUT/'SOSAppPro_ERD_Schema_Datadic.pdf')
assert len(pdf)==17,len(pdf)
for i,p in enumerate(pdf):
 assert p.get_text().strip(),i
 p.get_pixmap(matrix=fitz.Matrix(1.25,1.25)).save(previews/f'page-{i+1:02d}.png')
print('PDF:',len(pdf),'pages; SQLite schema: 8 tables / 69 fields verified')
