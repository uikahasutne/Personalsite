import {checkOutput, checkText, headers, robots} from './publish-security.mjs';
import { copyFile, writeFile, mkdir } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { publishedPosts } from './published-posts.mjs';
import { join, resolve } from 'node:path';
import { build, preview } from 'vite';

const here = fileURLToPath(new URL('.', import.meta.url));
const root = join(here, 'studio');
const pages = process.argv.includes('--pages');
const testing = process.argv.includes('--test-preview');
if (testing && pages) throw Error('测试预览不能输出到公开部署目录');
const origin = testing ? 'http://127.0.0.1:18080' : 'http://127.0.0.1:8080';
const posts = await publishedPosts(origin);
async function publicFile(path) {
  const response = await fetch(origin+path, {
    redirect:'error',signal:AbortSignal.timeout(15000),
  });
  if (!response.ok) throw Error('读取公开站点配置或图片失败 '+response.status);
  return response;
}
const settings = await (await publicFile('/api/v1/settings')).json();
const profile = await (await publicFile('/api/v1/profile')).json();
async function collection(name) {
  const rows = new Map();
  let total;
  for (let page=1; ;page++) {
    const batch = await (await publicFile('/api/v1/'+name+'?page='+page+'&size=20')).json();
    total ??= batch.total;
    if (!Number.isSafeInteger(total) || total !== batch.total || batch.page !== page || !Array.isArray(batch.items)) {
      throw Error(name+' 公开数据分页异常');
    }
    for (const item of batch.items) {
      if (!item.id || rows.has(item.id) || item.published === false) throw Error(name+' 公开记录异常');
      rows.set(item.id,item);
    }
    if (rows.size === total) return [...rows.values()];
    if (!batch.items.length || rows.size > total) throw Error(name+' 公开记录数量异常');
  }
}
const collections = {};
for (const name of ['moments','projects','games','music','albums','photos']) {
  collections[name] = await collection(name);
}
const { moments, albums, photos } = collections;
const publicAlbums = new Set(albums.map(album=>album.id));
if (photos.some(photo=>!publicAlbums.has(photo.albumId))) throw Error('照片缺少公开相册');
if (pages) {
  for (const post of posts) checkText(Object.values(post).join('\n'), '稿件 ' + post.slug);
  checkText(JSON.stringify({settings, profile, collections}), '站点公开配置与生活内容');
}
const records = Object.values(collections).flat();
const media = {};
const images = new Map();
const embedded = [profile.intro,...records.flatMap(row=>[row.text,row.description,row.review].filter(Boolean)),...posts.map(p=>p.markdown)].flatMap(text => text.match(/\/api\/v1\/media\/[0-9a-f]{32}/g) ?? []);
for (const path of new Set([...records.flatMap(row=>[row.cover,row.image]),profile.avatar,profile.photo,...moments.flatMap(m=>m.images),...embedded,...posts.flatMap(p=>[p.cover,p.categoryCover]),settings.logo,settings.avatar,...Object.values(settings.backgrounds)])) {
  if (!path) continue;
  if (!/^\/api\/v1\/media\/[0-9a-f]{32}$/.test(path)) throw Error('站点图片路径无效');
  const response = await publicFile(path);
  const ext = {'image/png':'png','image/jpeg':'jpg'}[response.headers.get('content-type')?.split(';')[0]];
  if (!ext) throw Error('站点图片类型无效');
  const file = path.slice(-32)+'.'+ext;
  media[path]='/site-media/'+file;
  images.set(file,new Uint8Array(await response.arrayBuffer()));
}
const rewrite = text => text.replace(/\/api\/v1\/media\/[0-9a-f]{32}/g, path => media[path]);
profile.avatar = media[profile.avatar] || '';
profile.photo = media[profile.photo] || '';
profile.intro = rewrite(profile.intro);
for (const item of records) {
  for (const field of ['cover','image']) if (item[field]) item[field] = media[item[field]];
  for (const field of ['text','description','review']) if (item[field]) item[field] = rewrite(item[field]);
}
for (const moment of moments) moment.images = moment.images.map(path => media[path]);
for (const post of posts) {
  if (post.categoryCover) post.categoryCover = media[post.categoryCover];
  if (post.cover) post.cover = media[post.cover];
  post.markdown = rewrite(post.markdown);
}
const escapeHtml = text => text.replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('>','&gt;').replaceAll('"','&quot;');

const outDir = join(here, '.local', pages ? 'published-pages-site' : testing ? 'test-visitor-preview' : 'published-visitor-preview');
let injected = false;
await build({
  root, publicDir: false, mode: 'static-preview', envDir: false,
  define: { 'import.meta.env.VITE_PUBLISHED_POSTS': JSON.stringify('yes') },
  configFile: join(here, 'vite.config.ts'),
  build: { outDir, emptyOutDir: true },
  plugins: [{
    name: 'visitor-content',
    enforce: 'pre',
    load(id) {
      if (resolve(id) === join(root, 'posts.ts')) {
        injected = true;
        return 'export const posts = ' + JSON.stringify(posts) + ';';
      }
    },
    buildEnd(error) {
      if (!error && !injected) throw Error('未能替换演示文章，已停止构建。');
    },
    transformIndexHtml: html => html
      .replace('<title>沿海手记</title>', () => '<title>'+escapeHtml(settings.seo.title || settings.name)+'</title>')
      .replace('name="description" content=""', () => 'name="description" content="'+escapeHtml(settings.seo.description || settings.signature)+'"')
      .replace(/<link rel="icon" href="[^"]+"[^>]*>/, tag => media[settings.logo] ? '<link rel="icon" href="'+media[settings.logo]+'" />' : tag),
  }],
});
await mkdir(join(outDir,'site-media'),{recursive:true});
for(const [file,bytes] of images) await writeFile(join(outDir,'site-media',file),bytes);
await writeFile(join(outDir,'profile.json'),JSON.stringify(profile));
for (const [name,items] of Object.entries(collections)) {
  await writeFile(join(outDir,name+'.json'),JSON.stringify(items));
}
await writeFile(join(outDir,'site-settings.json'),JSON.stringify({settings,media}));
for (const name of ['mark.svg', 'hill.png', 'desk.png', 'train.png', 'coast.wav']) {
  await copyFile(join(root, name), join(outDir, name));
}
if (pages) {
  await writeFile(join(outDir, '_headers'), headers);
  await writeFile(join(outDir, 'robots.txt'), robots);
  await writeFile(join(outDir, '_redirects'), 'https://metalpoison.pages.dev/* https://metalpoison.loc.cc/:splat 302\n');
  await checkOutput(outDir);
  console.log('Pages output:', outDir);
} else {
  // Serve only the compiled visitor files. No dev middleware or backend proxy.
  const server = await preview({
    root, configFile: false, publicDir: false,
    build: { outDir },
    preview: { host: '127.0.0.1', port: 5198, strictPort: true },
  });
  server.printUrls();
}
