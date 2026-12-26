import { readdir, readFile } from 'node:fs/promises';
import { extname, join, relative } from 'node:path';

const bots = [
  'GPTBot', 'OAI-SearchBot', 'ChatGPT-User', 'ClaudeBot', 'Claude-User', 'Claude-SearchBot',
  'anthropic-ai', 'CCBot', 'Google-Extended', 'Applebot-Extended', 'Bytespider',
  'Amazonbot', 'Meta-ExternalAgent', 'PerplexityBot', 'Perplexity-User', 'cohere-ai', 'DeepSeekBot',
];
export const robots = bots.map(name => 'User-agent: ' + name).join('\n') +
  '\nDisallow: /\n\nUser-agent: *\nAllow: /\n';

export const headers = [
  '/*',
  '  ! Access-Control-Allow-Origin',
  '  X-Content-Type-Options: nosniff',
  '  Referrer-Policy: strict-origin-when-cross-origin',
  '  X-Robots-Tag: noindex',
  '  X-Frame-Options: DENY',
  '  Strict-Transport-Security: max-age=86400',
  '  Permissions-Policy: camera=(), microphone=(), geolocation=(), payment=(), usb=()',
  "  Content-Security-Policy: frame-ancestors 'none'; base-uri 'none'; object-src 'none'; form-action 'self'",
  "  Content-Security-Policy-Report-Only: default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob: https:; media-src 'self' blob: https:; font-src 'self' data:; connect-src 'self'; worker-src 'self' blob:",
  // Pages combines overlapping values. Keep the versioned bundle rule disjoint.
  ...['/', '/index.html', '/404.html', '/d', '/d/*', '/articles/*', '/content/*',
    '/site-media/*', '/*.json', '/articles', '/notes', '/moments', '/music', '/albums',
    '/games', '/projects', '/about'].flatMap(path => [path, '  Cache-Control: no-store']),
  '/assets/*',
  '  Cache-Control: public, max-age=31536000, immutable',
  '',
].join('\n');

const checks = [
  ['本机文件路径', /(?:file:\/\/\/|[a-z]:[\\/](?:users|documents and settings|八股笔记|personalsite)[\\/]|typora-user-images[\\/]|\/(?:Users|home)\/[^/\s]+\/)/i],
  ['私钥', /-----BEGIN (?:[A-Z0-9]+ )*PRIVATE KEY-----/],
  ['访问凭据', /(?:gh[pousr]_[a-zA-Z0-9]{36,}|github_pat_[a-zA-Z0-9_]{50,}|sk-(?:proj-)?[a-zA-Z0-9_-]{40,}|AKIA[A-Z0-9]{16}|eyJ[\w-]{12,}\.eyJ[\w-]{12,}\.[\w-]{20,})/],
  ['敏感配置', /\b(?:JWT_SECRET|DB_PASSWORD|ADMIN_PASSWORD|CLOUDFLARE_API_TOKEN)\s*=\s*[^\s$]{6,}/i],
];
export function checkText(text, label) {
  for (const [kind, pattern] of checks) {
    if (pattern.test(text)) throw Error(label + ' 检出疑似' + kind + '，请核对后再发布。');
  }
}
export async function checkOutput(dir) {
  const allowed = new Set(['index.html','404.html','_headers','_redirects','robots.txt','mark.svg','hill.png','hill.webp','desk.png','train.png','coast.wav',
    'site-settings.json','profile.json','moments.json','projects.json','games.json','music.json','albums.json','photos.json']);
  for (const file of await readdir(dir, {recursive:true,withFileTypes:true})) {
    const path = join(file.parentPath, file.name);
    const name = relative(dir, path).replaceAll('\\','/');
    if (file.isDirectory() && ['assets','site-media','content'].includes(name)) continue;
    const ext = extname(file.name);
    const asset = /^assets\/[a-z0-9_-]+(?:\.[a-z0-9_-]+)*\.(?:js|css|png|jpg|webp|avif|svg|woff2?|ttf)$/i.test(name);
    const post = /^content\/(?:[a-f0-9]{64}\.json|r[a-z0-9]+-posts-[\w-]+\.js)$/.test(name);
    const media = /^site-media\/[a-f0-9]{32}(?:\.(?:png|jpg)|-(?:icon|avatar|cover)\.webp)$/.test(name);
    if (!file.isFile() || !(allowed.has(name) || asset || post || media)) {
      throw Error('部署目录存在非公开文件或链接，已停止上传：' + file.name);
    }
    if (['.html','.js','.css','.json','.svg','.txt'].includes(ext)) checkText(await readFile(path,'utf8'),file.name);
  }
}

// Only routes owned by the visitor router can fall back to the application.
export const redirects = [
  ...['/d','/articles','/notes','/moments','/music','/albums','/games','/projects','/about','/d/*','/articles/*']
    .map(path=>path+' / 200'),
  '',
].join('\n');
