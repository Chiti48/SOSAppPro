const fs = require('node:fs');
const {requireAuth} = require('../../../node_modules/firebase-tools/lib/requireAuth');
const {getGlobalDefaultAccount} = require('../../../node_modules/firebase-tools/lib/auth');
const rules = require('../../../node_modules/firebase-tools/lib/gcp/rules');
(async () => {
 const account = getGlobalDefaultAccount();
 await requireAuth({project:'sosapp-8a3ef', nonInteractive:true, user:account?.user, tokens:account?.tokens});
 const releases = await rules.listAllReleases('sosapp-8a3ef');
 for (const service of ['cloud.firestore','firebase.storage']) {
  const name = await rules.getLatestRulesetName('sosapp-8a3ef',service,releases);
  if (!name) { console.log(service + ': no active release'); continue; }
  const files = await rules.getRulesetContent(name);
  const content = files.map(f => f.content).join('\n');
  fs.writeFileSync(__dirname + '/' + service + '-before.rules',content);
  const local = fs.readFileSync(service==='cloud.firestore'?'firestore.rules':'storage.rules','utf8');
  console.log(JSON.stringify({service, identical:local.replace(/\r/g,'')===content.replace(/\r/g,''),hasChat:content.includes('/conversations/'),chars:content.length}));
 }
})().catch(e=> { console.error(e.message); process.exitCode=1; });
