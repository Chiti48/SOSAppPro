import { readFileSync, writeFileSync, existsSync, copyFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

export function cloudProperties(config, projectId = 'sosapp-8a3ef') {
  if (config.project_info?.project_id !== projectId || projectId.startsWith('demo-')) {
    throw new Error(`Expected Firebase project ${projectId}; configuration was not written.`);
  }
  const clients = (config.client ?? []).filter(c =>
    c.client_info?.android_client_info?.package_name === 'th.ac.rmutt.sosapppro');
  if (clients.length !== 1) throw new Error('Expected exactly one Android client for th.ac.rmutt.sosapppro.');
  const client = clients[0];
  const appId = client.client_info.mobilesdk_app_id;
  if (!/^1:[0-9]+:android:[a-zA-Z0-9]+$/.test(appId ?? '')) throw new Error('Invalid Firebase Android app ID.');
  if (appId.split(':')[1] !== String(config.project_info.project_number)) throw new Error('Firebase project number does not match app ID.');
  const apiKey = client.api_key?.[0]?.current_key;
  if (!/^[A-Za-z0-9_-]+$/.test(apiKey ?? '')) throw new Error('Missing or invalid Firebase API key.');
  const oauth = [...(client.oauth_client ?? []),
    ...(client.services?.appinvite_service?.other_platform_oauth_client ?? [])];
  const webIds = [...new Set(oauth.filter(c => c.client_type === 3).map(c => c.client_id))];
  if (webIds.length !== 1 || !/^[A-Za-z0-9_-]+\.apps\.googleusercontent\.com$/.test(webIds[0])) {
    throw new Error('Expected one Web OAuth client. Enable Google in Firebase Authentication, then fetch the SDK config again.');
  }
  const bucket = config.project_info.storage_bucket ?? '';
  if (bucket && !/^[a-z0-9][a-z0-9.-]+$/.test(bucket)) throw new Error('Invalid Storage bucket name.');
  return `# Generated from google-services.json. Do not add service account credentials.\nprojectId=${projectId}\nappId=${appId}\napiKey=${apiKey}\ngoogleClientId=${webIds[0]}\nemulatorHost=10.0.2.2\nstorageBucket=${bucket}\n`;
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  try {
    const root = fileURLToPath(new URL('../', import.meta.url));
    const source = resolve(process.argv[2] ?? resolve(root, 'app/google-services.json'));
    const output = resolve(root, 'cloud.properties');
    const content = cloudProperties(JSON.parse(readFileSync(source, 'utf8').replace(/^\uFEFF/, '')));
    if (existsSync(output)) copyFileSync(output, `${output}.bak`);
    writeFileSync(output, content, 'utf8');
    console.log('cloud.properties ready for sosapp-8a3ef / th.ac.rmutt.sosapppro.');
  } catch (error) {
    console.error(error.message);
    process.exitCode = 1;
  }
}
