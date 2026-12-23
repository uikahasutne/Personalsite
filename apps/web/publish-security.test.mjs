import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, rm, writeFile } from 'node:fs/promises';
import { join } from 'node:path';
import { tmpdir } from 'node:os';
import {checkOutput,checkText,robots} from './publish-security.mjs';

test('private content markers stop publishing without echoing the secret', () => {
  for (const sample of ['C:/Users/me/private.png','JWT_SECRET=example-not-a-real-key','ghp_'+'x'.repeat(36)]) {
    assert.throws(()=>checkText(sample,'test'),error=>!error.message.includes(sample));
  }
  checkText('Java 的 JWT_SECRET 环境变量和 https://example.com/demo.png','ok');
});
test('unexpected files in the upload directory are rejected', async () => {
  const dir = await mkdtemp(join(tmpdir(),'pages-check-'));
  try {
    await writeFile(join(dir,'index.html'),'<title>Public</title>');
    await checkOutput(dir);
    await writeFile(join(dir,'draft.json'),'{}');
    await assert.rejects(checkOutput(dir),/draft.json/);
  } finally { await rm(dir,{recursive:true}); }
});
test('AI crawler directives stay separate from the default group', () => {
  const [blocked,other] = robots.split('\n\n');
  for (const bot of ['GPTBot','ClaudeBot','Google-Extended','Bytespider']) assert.ok(blocked.includes('User-agent: '+bot));
  assert.ok(blocked.endsWith('Disallow: /'));
  assert.ok(other.includes('User-agent: *\nAllow: /'));
});
