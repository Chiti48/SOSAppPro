import { test } from 'node:test';
import assert from 'node:assert/strict';
import { cloudProperties } from '../scripts/import-firebase-config.mjs';

const fixture = () => ({
  project_info: { project_id: 'sosapp-8a3ef', project_number: '123456789' },
  client: [{ client_info: { mobilesdk_app_id: '1:123456789:android:abcdef', android_client_info: { package_name: 'th.ac.rmutt.sosapppro' } },
    api_key: [{ current_key: 'fixture-api-key' }],
    oauth_client: [{ client_type: 1, client_id: 'android.apps.googleusercontent.com' },
      { client_type: 3, client_id: 'web.apps.googleusercontent.com' }] }]
});

test('imports the matching Android app and chooses Web OAuth, not Android OAuth', () => {
  const value = fixture();
  value.client.unshift({ client_info: { android_client_info: { package_name: 'another.app' } } });
  assert.match(cloudProperties(value), /googleClientId=web\.apps\.googleusercontent\.com/);
  assert.match(cloudProperties(value), /projectId=sosapp-8a3ef/);
});
test('accepts Web OAuth in the services section and deduplicates repeated IDs', () => {
  const value = fixture();
  value.client[0].services = { appinvite_service: { other_platform_oauth_client: [value.client[0].oauth_client.pop()] } };
  assert.match(cloudProperties(value), /googleClientId=web\./);
  value.client[0].oauth_client.push(value.client[0].services.appinvite_service.other_platform_oauth_client[0]);
  assert.match(cloudProperties(value), /googleClientId=web\./);
});
test('rejects the wrong project or package', () => {
  const value = fixture();
  value.project_info.project_id = 'another-project';
  assert.throws(() => cloudProperties(value), /Expected Firebase project/);
  value.project_info.project_id = 'sosapp-8a3ef';
  value.client[0].client_info.android_client_info.package_name = 'th.ac.rmutt.sosapppro.emulator';
  assert.throws(() => cloudProperties(value), /exactly one Android client/);
});
test('rejects missing or ambiguous Web OAuth instead of creating unusable config', () => {
  const value = fixture();
  value.client[0].oauth_client.pop();
  assert.throws(() => cloudProperties(value), /Enable Google/);
  value.client[0].oauth_client.push({ client_type: 3, client_id: 'one.apps.googleusercontent.com' },
    { client_type: 3, client_id: 'two.apps.googleusercontent.com' });
  assert.throws(() => cloudProperties(value), /Expected one Web OAuth/);
});
test('rejects mismatched project numbers and malformed app IDs', () => {
  const value = fixture();
  value.project_info.project_number = '999';
  assert.throws(() => cloudProperties(value), /project number/);
  value.client[0].client_info.mobilesdk_app_id = '1:999:web:abcdef';
  assert.throws(() => cloudProperties(value), /Android app ID/);
});
test('rejects empty API keys and property injection', () => {
  const value = fixture();
  for (const key of ['', 'key\nprojectId=other', 'key\\other']) {
    value.client[0].api_key[0].current_key = key;
    assert.throws(() => cloudProperties(value), /API key/);
  }
});
test('imports optional Storage bucket and rejects invalid bucket injection', () => {
  const value = fixture();
  value.project_info.storage_bucket = 'sosapp-8a3ef.firebasestorage.app';
  assert.match(cloudProperties(value), /storageBucket=sosapp-8a3ef\.firebasestorage\.app/);
  value.project_info.storage_bucket = 'bucket\nprojectId=other';
  assert.throws(() => cloudProperties(value), /Storage bucket/);
});
