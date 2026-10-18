'use strict';
const map=L.map('map',{zoomControl:true}).setView([13.75,100.5],12);
// AndroidView may receive its final measured size after Leaflet initializes.
function resizeMap(){
 const height=window.innerHeight+'px';
 document.documentElement.style.height=height;document.body.style.height=height;document.getElementById('map').style.height=height;
 map.invalidateSize({pan:false});
}
window.addEventListener('resize',resizeMap);
new ResizeObserver(()=>map.invalidateSize({pan:false})).observe(document.getElementById('map'));
const tiles=L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',{maxZoom:19,updateWhenIdle:true,keepBuffer:1,
 attribution:'© <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> · <a href="https://www.openstreetmap.org/fixthemap">แก้ไขแผนที่</a>'});
const status=document.getElementById('status'),routePanel=document.getElementById('route');
const destination=L.circleMarker([0,0],{radius:10,color:'#fff',weight:3,fillColor:'#c22f4a',fillOpacity:1});
const you=L.circleMarker([0,0],{radius:8,color:'#8C3655',weight:3,fillColor:'#FFC0CB',fillOpacity:1});
const accuracy=L.circle([0,0],{color:'#c22f4a',weight:1,fillOpacity:.08});
let current=null,first=true,road=null,straight=null,lastRequest=0,requestId=0,abort=null,routeOrigin=null,routeTarget=null,paused=false;
tiles.on('tileerror',()=>{status.textContent='โหลดแผนที่ออนไลน์ไม่ได้ • ยังแสดงพิกัดและระยะตรงได้';});
const metres=n=>n<1000?Math.round(n)+' ม.':(n/1000).toFixed(1)+' กม.';
function instruction(step){const m=step.maneuver;const turns={left:'ซ้าย',right:'ขวา','slight left':'ซ้ายเล็กน้อย','slight right':'ขวาเล็กน้อย','sharp left':'ซ้ายหักศอก','sharp right':'ขวาหักศอก',straight:'ตรงไป',uturn:'กลับรถ'};
 if(m.type==='arrive')return 'ถึงบริเวณปลายทาง';
 if(m.type==='depart')return 'เริ่มเดินทาง'+(step.name?' บน '+step.name:'');
 return (m.type.includes('roundabout')?'ผ่านวงเวียน':turns[m.modifier]?'ไปทาง'+turns[m.modifier]:'ไปต่อ')+(step.name?' • '+step.name:'')+' '+metres(step.distance);}
function clearRoad(){if(road){map.removeLayer(road);road=null;}routePanel.replaceChildren();}
async function requestRoute(force=false){
 const s=current;if(paused||!s||!s.own||!s.navigate||s.stale)return;
 const now=Date.now();if(now-lastRequest<20000)return;
 if(!force&&routeOrigin&&map.distance(routeOrigin,s.own)<25&&map.distance(routeTarget,s.target)<25)return;
 lastRequest=now;const id=++requestId;if(abort)abort.abort();abort=new AbortController();
 clearRoad();routePanel.textContent='กำลังคำนวณเส้นทางออนไลน์…';
 const timeout=setTimeout(()=>abort.abort(),12000);
 try{
  const url='https://routing.openstreetmap.de/routed-'+s.mode+'/route/v1/driving/'+s.own[1]+','+s.own[0]+';'+s.target[1]+','+s.target[0]+'?overview=full&geometries=geojson&steps=true';
  const response=await fetch(url,{signal:abort.signal});if(!response.ok)throw Error('route');const data=await response.json();
  if(id!==requestId||!current.navigate)return;
  if(!data.routes||!data.routes.length||data.code!=='Ok')throw Error('no route');
  // Do not draw an obsolete route if the destination moved during the request.
  if(map.distance(s.target,current.target)>25||!current.own||map.distance(s.own,current.own)>50){routeOrigin=null;routePanel.textContent='ตำแหน่งเปลี่ยน • รอคำนวณเส้นทางใหม่';return;}
  const r=data.routes[0];const end=data.waypoints[1];
  if(end.distance>500)throw Error('far from road');
  road=L.geoJSON(r.geometry,{style:{color:'#8C3655',weight:6,opacity:.85}}).addTo(map);routeOrigin=s.own;routeTarget=s.target;
  routePanel.replaceChildren();const title=document.createElement('strong');title.textContent='เส้นทาง'+(s.mode==='foot'?'เดิน':'รถยนต์')+' '+metres(r.distance)+' • ประมาณ '+Math.ceil(r.duration/60)+' นาที';routePanel.append(title);
  const note=document.createElement('div');note.textContent='เส้นทางถนนจาก OSRM/FOSSGIS • ตรวจสภาพทางจริง';routePanel.append(note);
  for(const step of r.legs.flatMap(l=>l.steps).slice(0,50)){const row=document.createElement('div');row.className='route-step';row.textContent=instruction(step);routePanel.append(row);}
 }catch(e){if(id===requestId){routePanel.textContent='คำนวณเส้นทางไม่ได้ • เส้นประเป็นระยะตรง ไม่ใช่เส้นทางถนน';routeOrigin=null;}}
 finally{clearTimeout(timeout);}
}
window.updateLocation=s=>{
 resizeMap();
 const modeChanged=current&&current.mode!==s.mode;current=s;
 if(modeChanged){routeOrigin=null;clearRoad();}
 destination.setLatLng(s.target).addTo(map);accuracy.setLatLng(s.target).setRadius(s.accuracy).addTo(map);
 if(s.own){you.setLatLng(s.own).addTo(map);if(straight)map.removeLayer(straight);straight=L.polyline([s.own,s.target],{color:'#8C3655',weight:2,dashArray:'5 8'}).addTo(map);}
 else{map.removeLayer(you);if(straight){map.removeLayer(straight);straight=null;}}
 status.textContent=(s.stale?'พิกัดล้าสมัย • ':s.stopped?'หยุดแชร์แล้ว • ':'')+(s.own?'ระยะตรง '+metres(map.distance(s.own,s.target))+' • แดง: ปลายทาง / น้ำเงิน: คุณ':'แดง: ปลายทาง • เปิด GPS เพื่อแสดงตำแหน่งคุณ');
 // Start network tiles only after native initialization; slow/offline tiles must not delay page readiness.
 if(first){map.setView(s.target,16);tiles.addTo(map);first=false;}
 if(!s.navigate||s.stale||!s.own){++requestId;if(abort)abort.abort();clearRoad();routeOrigin=null;}
 else requestRoute(modeChanged);
};
window.centerLocations=()=>{if(!current)return;if(current.own)map.fitBounds([current.own,current.target],{padding:[40,70],maxZoom:17});else map.setView(current.target,16);};
window.pauseNavigation=()=>{paused=true;++requestId;if(abort)abort.abort();};
window.resumeNavigation=()=>{paused=false;};
setInterval(()=>requestRoute(),5000);
