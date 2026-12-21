import { readFile } from 'node:fs/promises';
import { importImages } from './markdown-images.mjs';
import { basename, dirname, resolve } from 'node:path';
import { parseEnv } from 'node:util';

const [file, slug, book, flag] = process.argv.slice(2);
if (!file?.toLowerCase().endsWith('.md') || !/^[a-z0-9]+(-[a-z0-9]+)*$/.test(slug ?? '') ||
    !book?.trim() || book.length > 40 || (flag && flag !== '--publish')) {
  throw Error('用法：node scripts/import-note.mjs 文件.md slug 笔记本名 [--publish]');
}
const env = parseEnv(await readFile(new URL('../.env', import.meta.url), 'utf8'));
if (!env.DB_URL?.startsWith('jdbc:mysql://127.0.0.1:13306/personalsite?') ||
    !env.ADMIN_USERNAME || !env.ADMIN_PASSWORD) throw Error('请配置本地内容库和管理员账号。');
const source = (await readFile(file, 'utf8')).replace(/^\uFEFF/, '').replaceAll('\r\n', '\n');
const first = source.match(/^#\s+([^\n]+)\n/);
const title = first?.[1].trim() || basename(file).slice(0, -3);
let markdown = source.slice(first?.[0].length ?? 0).replace(/^\n+/, '');
if (!markdown.trim()) throw Error('正文为空。');
const base = 'http://127.0.0.1:8080/api/v1';
async function post(path, payload, token) {
  const response = await fetch(base + '/admin/' + path, {
    method: 'POST', redirect: 'error', signal: AbortSignal.timeout(15000),
    headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}) },
    body: JSON.stringify(payload),
  });
  if (response.status === 409) throw Error('该 slug 已被使用，未覆盖现有稿件。');
  if (!response.ok) throw Error(path + ' 请求失败，HTTP ' + response.status);
  return response.json();
}
const { accessToken } = await post('auth/login', {
  username: env.ADMIN_USERNAME, password: env.ADMIN_PASSWORD,
});
markdown = await importImages(markdown, 'Bearer ' + accessToken, dirname(resolve(file)));
const status = flag === '--publish' ? 'PUBLISHED' : 'DRAFT';
const saved = await post('articles', {
  title, slug, markdown, status, contentType: 'NOTE', categoryName: book.trim(), tagNames: [], excerpt: '',
}, accessToken);
if (saved.slug !== slug || saved.status !== status || saved.markdown.trimEnd() !== markdown.trimEnd()) {
  throw Error('保存结果与源文件不一致，请到后台核对。');
}
console.log(status === 'DRAFT' ? '已存入本地草稿' : '已在本地发布', title, slug);
