import {checkOutput, checkText, headers, robots, redirects} from './publish-security.mjs';
import { copyFile, readFile, writeFile, mkdir } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { publicContent, publicFile, verifyRevision } from './release-content.mjs';
import { join, resolve } from 'node:path';
import { build, preview } from 'vite';
import { createHash } from 'node:crypto';
import sharp from 'sharp';

const here = fileURLToPath(new URL('.', import.meta.url));
const root = join(here, 'studio');
const pages = process.argv.includes('--pages');
const testing = process.argv.includes('--test-preview');
if (testing && pages) throw Error('测试预览不能输出到公开部署目录');
const origin = testing ? 'http://127.0.0.1:18080' : 'http://127.0.0.1:8080';
const snapshot = await publicContent(origin);
const revision = verifyRevision(snapshot, pages && process.env.BLOG_APPROVED_REVISION);
const {posts,settings,profile,collections} = snapshot;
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
const dimensions = {};
const thumbnails = {};
const covers = {};
const coverPaths = new Set(posts.flatMap(post => [post.cover, post.categoryCover]));
let icon = '';
const embedded = [profile.intro,...records.flatMap(row=>[row.text,row.description,row.review].filter(Boolean)),...posts.map(p=>p.markdown)].flatMap(text => text.match(/\/api\/v1\/media\/[0-9a-f]{32}/g) ?? []);
for (const path of new Set([...records.flatMap(row=>[row.cover,row.image]),profile.avatar,profile.photo,...moments.flatMap(m=>m.images),...embedded,...posts.flatMap(p=>[p.cover,p.categoryCover]),settings.logo,settings.avatar,...Object.values(settings.backgrounds)])) {
  if (!path) continue;
  if (!/^\/api\/v1\/media\/[0-9a-f]{32}$/.test(path)) throw Error('站点图片路径无效');
  const response = await publicFile(origin, path);
  const ext = {'image/png':'png','image/jpeg':'jpg'}[response.headers.get('content-type')?.split(';')[0]];
  if (!ext) throw Error('站点图片类型无效');
  const file = path.slice(-32)+'.'+ext;
  media[path]='/site-media/'+file;
  const bytes = new Uint8Array(await response.arrayBuffer());
  images.set(file,bytes);
  const image = sharp(bytes);
  const info = await image.metadata().catch(() => null);
  if (!info) continue;
  const {width,height} = info.autoOrient;
  dimensions[media[path]] = [width,height];
  if (info.pages || width * height > 32000000) continue;
  async function variant(kind, size, quality) {
    const pipeline = image.clone().autoOrient();
    if (size) pipeline.resize(size,size,{fit:'inside',withoutEnlargement:true});
    const output = await pipeline.webp({quality,smartSubsample:true}).toBuffer();
    if (output.length >= bytes.length) return media[path];
    // A tiny public icon otherwise costs one extra round trip after the page loads.
    if (kind === 'icon' && output.length <= 4096) return 'data:image/webp;base64,'+output.toString('base64');
    const name = path.slice(-32)+'-'+kind+'.webp';
    images.set(name,output);
    return '/site-media/'+name;
  }
  if (path === settings.logo) icon = await variant('icon',64,92);
  if (path === settings.logo || path === settings.avatar) thumbnails[path] = await variant('avatar',320,92);
  if (coverPaths.has(path) && bytes.length > 80000) covers[media[path]] = await variant('cover',0,83);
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

const outDir = join(here, '.local', pages ? (process.env.BLOG_APPROVED_REVISION ? 'admin-pages-site' : 'published-pages-site') : testing ? 'test-visitor-preview' : 'published-visitor-preview');
// Never reuse an asset URL that an edge may have cached during deployment propagation.
const version = 'r' + Date.now().toString(36) + '-';
const prefix = pages ? 'assets/' + version : 'assets/';
const bodies = new Map();
const catalog = posts.map(post => {
  const body = JSON.stringify(post.markdown);
  const file = createHash('sha256').update(body).digest('hex')+'.json';
  bodies.set(file,body);
  return {...post, markdown:'', bodyUrl:'/content/'+file};
});
let injected = false;
const output = await build({
  root, publicDir: false, mode: 'static-preview', envDir: false,
  define: { 'import.meta.env.VITE_PUBLISHED_POSTS': JSON.stringify('yes') },
  configFile: join(here, 'vite.config.ts'),
  build: {
    outDir, emptyOutDir:true,
    rollupOptions: { output: {
      entryFileNames:prefix+'[name]-[hash].js',
      chunkFileNames:chunk => (chunk.name === 'posts' ? 'content/'+version : prefix)+'[name]-[hash].js',
      assetFileNames:prefix+'[name]-[hash][extname]',
    } },
  },
  plugins: [{
    name: 'visitor-content',
    enforce: 'pre',
    load(id) {
      if (resolve(id) === join(root, 'posts.ts')) {
        injected = true;
        return 'export const posts = ' + JSON.stringify(catalog) + ';';
      }
    },
    buildEnd(error) {
      if (!error && !injected) throw Error('未能替换演示文章，已停止构建。');
    },
    transformIndexHtml: html => html
      .replace('<title>沿海手记</title>', () => '<title>'+escapeHtml(settings.seo.title || settings.name)+'</title>')
      .replace('name="description" content=""', () => 'name="description" content="'+escapeHtml(settings.seo.description || settings.signature)+'"')
      .replace(/<link rel="icon" href="[^"]+"[^>]*>/, tag => media[settings.logo] ? '<link rel="icon" href="'+(icon || media[settings.logo])+'" />' : tag),
  }],
});
// Never allow the published catalog to migrate into an immutable application chunk.
const catalogChunks = output.output.filter(chunk => chunk.type === 'chunk' &&
  Object.keys(chunk.modules).some(id => resolve(id) === join(root,'posts.ts')));
if (catalogChunks.length !== 1 || !catalogChunks[0].fileName.startsWith('content/')) {
  throw Error('稿件索引未独立输出，已停止发布。');
}
// Only follow static imports. In particular, don't preload all the languages
// and diagram engines referenced by the Markdown reader.
const chunks = new Map(output.output.filter(item => item.type === 'chunk').map(item => [item.fileName,item]));
const reader = [...chunks.values()].find(item => item.name === 'NotePage');
const dependencies = new Set();
function collect(chunk) {
  if (!chunk || chunk.isEntry || dependencies.has(chunk.fileName)) return;
  dependencies.add(chunk.fileName);
  for (const css of chunk.viteMetadata?.importedCss ?? []) dependencies.add(css);
  for (const name of chunk.imports) collect(chunks.get(name));
}
collect(reader);
const settingsJson = JSON.stringify({settings,media,thumbnails,dimensions,covers});
const hints = {
  modules: [catalogChunks[0].fileName,...dependencies].map(path => '/'+path),
  notes: catalog.filter(p => p.contentType === 'NOTE').map(p => [p.slug,p.bodyUrl,covers[p.cover] || p.cover]),
};
// Bound HTML growth for large libraries. Only public data enters the no-store
// document. Keep user text out of executable script and escape closing tags.
function dataBlock(id,json) {
  return '<script type="application/json" id="'+id+'">'+json.replaceAll('<','\\u003c')+'</script>';
}
const settingsBlock = Buffer.byteLength(settingsJson) <= 65536
  ? dataBlock('site-snapshot',settingsJson)
  : '<link rel="preload" href="/site-settings.json" as="fetch" crossorigin />';
if (Buffer.byteLength(JSON.stringify(hints.notes)) > 32768) hints.notes = [];
const indexPath = join(outDir,'index.html');
const html = await readFile(indexPath,'utf8');
const marker = '<!-- public-snapshot -->';
if (!html.includes(marker)) throw Error('未找到站点快照插入位置');
await writeFile(indexPath,html.replace(marker,() => settingsBlock + dataBlock('reader-hints',JSON.stringify(hints))));
await mkdir(join(outDir,'content'),{recursive:true});
for (const [file,body] of bodies) await writeFile(join(outDir,'content',file),body);
await mkdir(join(outDir,'site-media'),{recursive:true});
for(const [file,bytes] of images) await writeFile(join(outDir,'site-media',file),bytes);
await writeFile(join(outDir,'profile.json'),JSON.stringify(profile));
for (const [name,items] of Object.entries(collections)) {
  await writeFile(join(outDir,name+'.json'),JSON.stringify(items));
}
await writeFile(join(outDir,'site-settings.json'),settingsJson);
for (const name of ['mark.svg', 'hill.png', 'hill.webp', 'desk.png', 'train.png', 'coast.wav']) {
  await copyFile(join(root, name), join(outDir, name));
}
if (pages) {
  await writeFile(join(outDir, '_headers'), headers);
  await writeFile(join(outDir, 'robots.txt'), robots);
  await writeFile(join(outDir, '_redirects'), redirects);
  await writeFile(join(outDir, '404.html'), '<!doctype html><meta charset="utf-8"><title>404</title><p>未找到该资源。<a href="/">返回首页</a></p>');
  await checkOutput(outDir);
  verifyRevision(await publicContent(origin), revision);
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
