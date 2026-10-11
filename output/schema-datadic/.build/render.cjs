const fs = require('fs');
const sharp = require('C:/Users/gtsgr/.cache/codex-runtimes/codex-primary-runtime/dependencies/node/node_modules/sharp');
(async()=>{ for (const name of ['ER_Room_SOS','ER_Room_Chat','Schema_Firebase']) { await sharp('../deliverables/'+name+'.svg',{density:144}).png().toFile(name+'.png'); } })();
