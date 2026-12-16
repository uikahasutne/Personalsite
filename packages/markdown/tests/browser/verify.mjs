/**
 * Real-browser verification for @blog/markdown.
 *
 * Usage (from the package directory, after pnpm install):
 *   pnpm test:browser
 *
 * The script builds examples/demo with Vite into a system temp directory,
 * serves it on 127.0.0.1, drives system Chrome/Edge via playwright-core and
 * writes screenshots + verify-report.json into the evidence directory
 * (T05R_EVIDENCE_DIR or <os tmpdir>/t05r-markdown-evidence).
 */
import { createServer } from 'node:http';
import { existsSync, mkdirSync, readFileSync, rmSync, statSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { extname, join, normalize, resolve, sep } from 'node:path';
import { fileURLToPath } from 'node:url';
import { chromium } from 'playwright-core';
import { build } from 'vite';

const packageRoot = resolve(fileURLToPath(new URL('../..', import.meta.url)));
const evidenceDir = process.env.T05R_EVIDENCE_DIR
  ? resolve(process.env.T05R_EVIDENCE_DIR)
  : join(tmpdir(), 't05r-markdown-evidence');
const distDir = join(evidenceDir, 'demo-dist');
mkdirSync(evidenceDir, { recursive: true });
rmSync(distDir, { recursive: true, force: true });

const checks = [];
function check(name, condition, detail = '') {
  const ok = Boolean(condition);
  checks.push({ name, ok, detail: ok ? '' : String(detail) });
  if (!ok) console.error(`FAIL  ${name}${detail ? ` — ${detail}` : ''}`);
  else console.log(`ok    ${name}`);
}

function findBrowser() {
  const candidates = [
    process.env.CHROME_PATH,
    'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe',
    'C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe',
    'C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe',
    'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',
    '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome',
    '/usr/bin/google-chrome',
    '/usr/bin/chromium',
    '/usr/bin/chromium-browser',
  ];
  for (const candidate of candidates) {
    if (candidate && existsSync(candidate)) return candidate;
  }
  throw new Error('Chrome/Edge executable not found. Set CHROME_PATH.');
}

const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.mjs': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.map': 'application/json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.woff': 'font/woff',
  '.woff2': 'font/woff2',
  '.ttf': 'font/ttf',
};

console.log(`Building demo into ${distDir} ...`);
await build({
  configFile: join(packageRoot, 'examples/demo/vite.config.ts'),
  logLevel: 'warn',
  build: { outDir: distDir, emptyOutDir: true },
});

const manifest = JSON.parse(readFileSync(join(distDir, '.vite', 'manifest.json'), 'utf8'));
const manifestEntries = Object.entries(manifest);
const filesWhere = (predicate) =>
  new Set(manifestEntries.filter(([key]) => predicate(key)).map(([, value]) => value.file));
const highlightCoreFiles = filesWhere((key) =>
  /\/highlight\.js@[^/]+\/node_modules\/highlight\.js\/es\/core\.js$/.test(key),
);
const highlightLanguageFiles = filesWhere((key) =>
  /\/highlight\.js@[^/]+\/node_modules\/highlight\.js\/es\/languages\/[^/]+\.js$/.test(key),
);
const highlightTsFiles = filesWhere((key) =>
  /\/highlight\.js@[^/]+\/node_modules\/highlight\.js\/es\/languages\/typescript\.js$/.test(key),
);
const highlightPythonFiles = filesWhere((key) =>
  /\/highlight\.js@[^/]+\/node_modules\/highlight\.js\/es\/languages\/python\.js$/.test(key),
);
const katexJsFiles = filesWhere((key) =>
  /\/katex@[^/]+\/node_modules\/katex\/dist\/katex\.mjs$/.test(key),
);
const katexCssFiles = filesWhere((key) =>
  /\/katex@[^/]+\/node_modules\/katex\/dist\/katex\.min\.css$/.test(key),
);
const mermaidCoreFiles = filesWhere((key) =>
  /\/mermaid@[^/]+\/node_modules\/mermaid\/dist\/mermaid\.core\.mjs$/.test(key),
);

const server = createServer((request, response) => {
  try {
    const url = new URL(request.url ?? '/', 'http://127.0.0.1');
    let relative = decodeURIComponent(url.pathname);
    if (relative === '/') relative = '/index.html';
    const filePath = normalize(join(distDir, relative));
    if (filePath !== distDir && !filePath.startsWith(distDir + sep)) {
      response.writeHead(403);
      response.end('forbidden');
      return;
    }
    if (!existsSync(filePath) || statSync(filePath).isDirectory()) {
      response.writeHead(404);
      response.end('not found');
      return;
    }
    response.writeHead(200, {
      'Content-Type': MIME[extname(filePath).toLowerCase()] ?? 'application/octet-stream',
    });
    response.end(readFileSync(filePath));
  } catch {
    response.writeHead(500);
    response.end('server error');
  }
});
await new Promise((resolveListen) => server.listen(0, '127.0.0.1', resolveListen));
const port = server.address().port;
const baseUrl = `http://127.0.0.1:${port}`;
console.log(`Serving demo on ${baseUrl}`);

const browserPath = findBrowser();
console.log(`Using browser ${browserPath}`);
const browser = await chromium.launch({
  executablePath: browserPath,
  headless: true,
  args: ['--disable-gpu', '--hide-scrollbars'],
});
const context = await browser.newContext({
  viewport: { width: 1440, height: 900 },
  deviceScaleFactor: 1,
});
await context.grantPermissions(['clipboard-read', 'clipboard-write'], { origin: baseUrl });

const externalAttempts = [];
await context.route('**/*', (route) => {
  const url = route.request().url();
  if (
    url.startsWith(baseUrl + '/') ||
    url === baseUrl ||
    url.startsWith('data:') ||
    url.startsWith('blob:') ||
    url.startsWith('about:')
  ) {
    return route.continue();
  }
  externalAttempts.push(url);
  return route.abort();
});

function requestedAssets(requestUrls) {
  const assets = new Set();
  for (const url of requestUrls) {
    if (url.startsWith(baseUrl + '/')) {
      assets.add(decodeURIComponent(url.slice(baseUrl.length + 1).split('?')[0]));
    }
  }
  return assets;
}

async function openPage() {
  const page = await context.newPage();
  const requests = [];
  const consoleErrors = [];
  const pageErrors = [];
  page.on('request', (request) => requests.push(request.url()));
  page.on('console', (message) => {
    if (message.type() === 'error') consoleErrors.push(message.text());
  });
  page.on('pageerror', (error) => pageErrors.push(String(error)));
  return { page, requests, consoleErrors, pageErrors };
}

const screenshots = [];
async function snap(page, name, options = {}) {
  const path = join(evidenceDir, name);
  await page.screenshot({ path, ...options });
  screenshots.push(path);
}

const lazyReport = {};

try {
  /* ---------------------------- lazy loading ---------------------------- */
  for (const mode of ['plain', 'code', 'math', 'mermaid']) {
    const session = await openPage();
    const { page, requests } = session;
    await page.goto(`${baseUrl}/?mode=${mode}`, { waitUntil: 'networkidle' });
    await page.waitForSelector('.md-reader .md-content');
    await page.waitForTimeout(600);
    if (mode === 'code') {
      await page.waitForFunction(
        () => document.querySelector('.md-code')?.getAttribute('data-md-highlighted') === 'true',
        null,
        { timeout: 15000 },
      );
    }
    if (mode === 'math') {
      await page.waitForFunction(
        () => document.querySelector('[data-md-math]')?.getAttribute('data-md-math-state') === 'ready',
        null,
        { timeout: 15000 },
      );
    }
    if (mode === 'mermaid') {
      await page.waitForFunction(
        () => document.querySelector('.md-mermaid')?.getAttribute('data-md-mermaid-state') === 'ready',
        null,
        { timeout: 20000 },
      );
    }
    await page.waitForTimeout(300);

    const assets = requestedAssets(requests);
    const hasAny = (set) => [...assets].some((asset) => set.has(asset));
    const lazy = {
      assets: [...assets].sort(),
      highlightCore: hasAny(highlightCoreFiles),
      highlightLanguage: [...assets].some((asset) => highlightLanguageFiles.has(asset)),
      highlightTypeScript: [...assets].some((asset) => highlightTsFiles.has(asset)),
      highlightPython: [...assets].some((asset) => highlightPythonFiles.has(asset)),
      katexJs: hasAny(katexJsFiles),
      katexCss: hasAny(katexCssFiles),
      mermaidCore: hasAny(mermaidCoreFiles),
    };
    lazyReport[mode] = lazy;

    if (mode !== 'mermaid') {
      check(`${mode}: Mermaid core chunk not requested`, !lazy.mermaidCore, lazy.assets.join(', '));
    }
    if (mode !== 'code') {
      check(
        `${mode}: highlight.js core chunk not requested`,
        !lazy.highlightCore,
        lazy.assets.join(', '),
      );
      check(
        `${mode}: highlight.js language chunks not requested`,
        !lazy.highlightLanguage,
        lazy.assets.join(', '),
      );
    }
    if (mode !== 'math') {
      check(`${mode}: KaTeX stylesheet not requested`, !lazy.katexCss, lazy.assets.join(', '));
    }

    if (mode === 'plain') {
      check('plain: KaTeX JS not requested', !lazy.katexJs, lazy.assets.join(', '));
    }
    if (mode === 'code') {
      check('code: highlight.js core requested', lazy.highlightCore, lazy.assets.join(', '));
      check('code: TypeScript grammar requested', lazy.highlightTypeScript, lazy.assets.join(', '));
      check('code: Python grammar not requested', !lazy.highlightPython, lazy.assets.join(', '));
      check('code: KaTeX JS not requested', !lazy.katexJs, lazy.assets.join(', '));
    }
    if (mode === 'math') {
      check('math: KaTeX JS requested', lazy.katexJs, lazy.assets.join(', '));
      check('math: KaTeX CSS requested', lazy.katexCss, lazy.assets.join(', '));
      check('math: highlight.js core not requested', !lazy.highlightCore, lazy.assets.join(', '));
    }
    if (mode === 'mermaid') {
      check('mermaid: Mermaid core chunk requested', lazy.mermaidCore, lazy.assets.join(', '));
      check(
        'mermaid: KaTeX JS and stylesheet not requested',
        !lazy.katexJs && !lazy.katexCss,
        lazy.assets.join(', '),
      );
    }
    check(`${mode}: no page errors`, session.pageErrors.length === 0, session.pageErrors.join(' | '));
    check(
      `${mode}: no unexpected console errors`,
      session.consoleErrors.length === 0,
      session.consoleErrors.join(' | '),
    );
    await page.close();
  }

  /* ------------------------------ full article -------------------------- */
  const full = await openPage();
  const page = full.page;
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto(`${baseUrl}/?mode=full`, { waitUntil: 'networkidle' });
  await page.waitForFunction(
    () => {
      const mermaid = document.querySelector('.md-mermaid');
      const code = document.querySelector('.md-code');
      const math = document.querySelector('[data-md-math]');
      const image = document.querySelector('img.md-image');
      return (
        mermaid?.getAttribute('data-md-mermaid-state') === 'ready' &&
        code?.getAttribute('data-md-highlighted') === 'true' &&
        math?.getAttribute('data-md-math-state') === 'ready' &&
        image instanceof HTMLImageElement &&
        image.complete &&
        image.naturalWidth > 0
      );
    },
    null,
    { timeout: 30000 },
  );
  await page.waitForTimeout(300);

  const fullFacts = await page.evaluate(() => {
    const reader = document.querySelector('.md-reader');
    const codeBlocks = Array.from(document.querySelectorAll('.md-code'));
    const maths = Array.from(document.querySelectorAll('[data-md-math]'));
    const mermaid = document.querySelector('.md-mermaid');
    const iframe = document.querySelector('iframe.md-mermaid-frame');
    const image = document.querySelector('img.md-image');
    const tocItems = Array.from(document.querySelectorAll('[data-testid="toc-list"] li'));
    const headings = Array.from(document.querySelectorAll('.md-reader h1,.md-reader h2,.md-reader h3'));
    return {
      hasReader: Boolean(reader),
      readerPreview: reader?.getAttribute('data-md-preview'),
      readerTheme: reader?.getAttribute('data-md-theme'),
      headingIds: headings.map((h) => h.id),
      headingTexts: headings.map((h) => h.textContent?.trim() ?? ''),
      tocIds: tocItems.map((li) => li.getAttribute('data-toc-id')),
      tocTexts: tocItems.map((li) => li.textContent?.trim() ?? ''),
      codeCount: codeBlocks.length,
      codeLangs: codeBlocks.map((c) => c.getAttribute('data-lang')),
      codeHighlighted: codeBlocks.map((c) => c.getAttribute('data-md-highlighted')),
      tsHtml: document.querySelector('.md-code[data-lang="ts"] code')?.innerHTML ?? '',
      tsText: document.querySelector('.md-code[data-lang="ts"] code')?.textContent ?? '',
      pythonText: document.querySelector('.md-code[data-lang="python"] code')?.textContent ?? '',
      mathStates: maths.map((m) => m.getAttribute('data-md-math-state')),
      katexCount: document.querySelectorAll('.katex').length,
      katexDisplayCount: document.querySelectorAll('.katex-display').length,
      mathmlCount: document.querySelectorAll('.md-reader math').length,
      mermaidState: mermaid?.getAttribute('data-md-mermaid-state'),
      iframeSandbox: iframe?.getAttribute('sandbox'),
      iframeTitle: iframe?.getAttribute('title'),
      iframeSrcdoc: iframe?.getAttribute('srcdoc') ?? '',
      iframeRect: iframe
        ? {
            width: iframe.getBoundingClientRect().width,
            height: iframe.getBoundingClientRect().height,
          }
        : null,
      imageSrc: image?.getAttribute('src'),
      imageNaturalWidth: image?.naturalWidth ?? 0,
      imageRole: image?.getAttribute('role'),
      imageTabindex: image?.getAttribute('tabindex'),
      externalLink: (() => {
        const link = document.querySelector('a.md-link[href="https://example.com/blog"]');
        return link
          ? { target: link.getAttribute('target'), rel: link.getAttribute('rel') }
          : null;
      })(),
      internalLink: (() => {
        const link = document.querySelector('a.md-link[href="/articles/hello-world"]');
        return link ? { target: link.getAttribute('target'), rel: link.getAttribute('rel') } : null;
      })(),
      rawScriptCount: document.querySelectorAll('.md-content script').length,
      eventAttrCount: Array.from(document.querySelectorAll('.md-content *')).filter((el) =>
        Array.from(el.attributes).some((attr) => /^on/i.test(attr.name)),
      ).length,
      codeBackground: getComputedStyle(
        document.querySelector('.md-code[data-lang="ts"]'),
      ).backgroundColor,
    };
  });

  check('full: reader mounted', fullFacts.hasReader);
  check('full: not in preview mode', fullFacts.readerPreview === null, fullFacts.readerPreview);
  check('full: light theme by default', fullFacts.readerTheme === 'light', fullFacts.readerTheme);
  check(
    'full: heading ids unique and duplicate-safe',
    new Set(fullFacts.headingIds).size === fullFacts.headingIds.length &&
      fullFacts.headingIds.includes('小结') &&
      fullFacts.headingIds.includes('小结-2') &&
      fullFacts.headingIds.includes('小结-3') &&
      fullFacts.headingIds.includes('你好世界'),
    fullFacts.headingIds.join(','),
  );
  check(
    'full: toc event matches rendered headings',
    JSON.stringify(fullFacts.tocIds) === JSON.stringify(fullFacts.headingIds) &&
      JSON.stringify(fullFacts.tocTexts) === JSON.stringify(fullFacts.headingTexts),
    JSON.stringify({ tocIds: fullFacts.tocIds, headingIds: fullFacts.headingIds }),
  );
  check(
    'full: two highlighted code blocks (ts + python)',
    fullFacts.codeCount === 2 &&
      fullFacts.codeLangs.join(',') === 'ts,python' &&
      fullFacts.codeHighlighted.join(',') === 'true,true' &&
      fullFacts.tsHtml.includes('hljs-keyword'),
    JSON.stringify({ langs: fullFacts.codeLangs, highlighted: fullFacts.codeHighlighted }),
  );
  check(
    'full: code text preserves original Chinese comment and Python source',
    fullFacts.tsText.includes('interface Article {') &&
      fullFacts.tsText.includes('// 中文约 300 字/分钟') &&
      fullFacts.pythonText.includes('def greet(name: str) -> str:'),
    fullFacts.tsText.slice(0, 120),
  );
  check(
    'full: KaTeX renders inline and display math with MathML',
    fullFacts.mathStates.join(',') === 'ready,ready' &&
      fullFacts.katexCount >= 2 &&
      fullFacts.katexDisplayCount === 1 &&
      fullFacts.mathmlCount >= 2,
    JSON.stringify({
      states: fullFacts.mathStates,
      katex: fullFacts.katexCount,
      display: fullFacts.katexDisplayCount,
      mathml: fullFacts.mathmlCount,
    }),
  );
  check(
    'full: mermaid diagram rendered in sandboxed iframe with CSP',
    fullFacts.mermaidState === 'ready' &&
      fullFacts.iframeSandbox === '' &&
      fullFacts.iframeTitle === 'Mermaid 图表' &&
      fullFacts.iframeSrcdoc.includes('Content-Security-Policy') &&
      fullFacts.iframeSrcdoc.includes("default-src 'none'") &&
      fullFacts.iframeSrcdoc.includes('<svg') &&
      !fullFacts.iframeSrcdoc.includes('<script') &&
      !fullFacts.iframeSrcdoc.toLowerCase().includes('foreignobject'),
    JSON.stringify({
      state: fullFacts.mermaidState,
      sandbox: fullFacts.iframeSandbox,
      title: fullFacts.iframeTitle,
    }),
  );
  check(
    'full: mermaid iframe has non-zero responsive layout box',
    Boolean(fullFacts.iframeRect) &&
      fullFacts.iframeRect.width > 200 &&
      fullFacts.iframeRect.height > 60,
    JSON.stringify(fullFacts.iframeRect),
  );
  check(
    'full: local image loaded with zoom affordances',
    fullFacts.imageSrc === '/demo-landscape.svg' &&
      fullFacts.imageNaturalWidth > 0 &&
      fullFacts.imageRole === 'button' &&
      fullFacts.imageTabindex === '0',
    JSON.stringify({ src: fullFacts.imageSrc, naturalWidth: fullFacts.imageNaturalWidth }),
  );
  check(
    'full: external link opens safely, internal link stays in tab',
    fullFacts.externalLink?.target === '_blank' &&
      fullFacts.externalLink?.rel === 'noopener noreferrer nofollow' &&
      fullFacts.internalLink?.target === null &&
      fullFacts.internalLink?.rel === null,
    JSON.stringify({ external: fullFacts.externalLink, internal: fullFacts.internalLink }),
  );
  check(
    'full: no scripts or event handler attributes in content',
    fullFacts.rawScriptCount === 0 && fullFacts.eventAttrCount === 0,
    JSON.stringify({ scripts: fullFacts.rawScriptCount, eventAttrs: fullFacts.eventAttrCount }),
  );
  check(
    'full: light code background applied via tokens/CSS',
    fullFacts.codeBackground === 'rgb(244, 240, 251)',
    fullFacts.codeBackground,
  );

  const frame = page.frames().find((candidate) => candidate !== page.mainFrame());
  check('full: mermaid iframe frame exists', Boolean(frame));
  if (frame) {
    const frameFacts = await frame.evaluate(() => {
      const svg = document.querySelector('svg');
      const rect = svg?.getBoundingClientRect();
      return {
        hasSvg: Boolean(svg),
        svgRect: rect ? { width: rect.width, height: rect.height } : null,
        text: document.body?.textContent ?? '',
        forbiddenCount: document.querySelectorAll('script, iframe, foreignObject, image, object, embed').length,
        eventAttrCount: Array.from(document.querySelectorAll('*')).filter((el) =>
          Array.from(el.attributes).some((attr) => /^on/i.test(attr.name)),
        ).length,
        xss: window.__xss ?? null,
      };
    });
    check(
      'full: mermaid iframe contains real SVG diagram text',
      frameFacts.hasSvg &&
        frameFacts.text.includes('读取 Markdown') &&
        frameFacts.text.includes('安全解析'),
      frameFacts.text.slice(0, 120),
    );
    check(
      'full: mermaid SVG is laid out with visible dimensions inside the frame',
      Boolean(frameFacts.svgRect) &&
        frameFacts.svgRect.width > 100 &&
        frameFacts.svgRect.height > 20,
      JSON.stringify(frameFacts.svgRect),
    );
    check(
      'full: mermaid iframe has no scripts/handlers/foreign content',
      frameFacts.forbiddenCount === 0 && frameFacts.eventAttrCount === 0 && frameFacts.xss === null,
      JSON.stringify(frameFacts),
    );
  }

  await snap(page, 'desktop-1440-light-full.png', { fullPage: true });
  await snap(page, 'desktop-1440-light-viewport.png');

  /* copy button */
  const copyButton = page.locator('.md-code[data-lang="ts"] [data-md-copy]');
  await copyButton.click();
  await page.waitForFunction(
    () =>
      document.querySelector('.md-code[data-lang="ts"] [data-md-copy-label]')?.textContent ===
      '已复制',
    null,
    { timeout: 5000 },
  );
  const clipboardText = await page.evaluate(() => navigator.clipboard.readText());
  const tsText = await page.locator('.md-code[data-lang="ts"] code').textContent();
  // Windows normalizes clipboard line endings to CRLF; content must match
  // exactly once platform newline normalization is undone.
  const normalizedClipboard = clipboardText.replace(/\r\n/g, '\n');
  check(
    'full: copy button copies the exact original TypeScript source',
    normalizedClipboard === tsText && normalizedClipboard.includes('// 中文约 300 字/分钟'),
    JSON.stringify({ clipboard: clipboardText.slice(0, 80), expected: tsText?.slice(0, 80) }),
  );
  check(
    'full: copy feedback is localized and announced',
    (await page.locator('.md-reader [role="status"]').last().textContent()) === '已复制',
  );
  await page.waitForTimeout(2300);
  check(
    'full: copy label resets to idle text',
    (await copyButton.locator('[data-md-copy-label]').textContent()) === '复制代码',
  );

  /* image lightbox keyboard interaction */
  await page.locator('img.md-image').focus();
  await page.keyboard.press('Enter');
  await page.waitForSelector('[data-md-lightbox]');
  const lightboxOpen = await page.evaluate(() => ({
    dialogRole: document.querySelector('[data-md-lightbox] [role="dialog"]')?.getAttribute('role'),
    ariaModal: document.querySelector('[data-md-lightbox] [role="dialog"]')?.getAttribute('aria-modal'),
    ariaLabel: document.querySelector('[data-md-lightbox] [role="dialog"]')?.getAttribute('aria-label'),
    imageSrc: document.querySelector('[data-md-lightbox-image]')?.getAttribute('src'),
    activeIsClose: document.activeElement?.classList.contains('md-lightbox-close') ?? false,
    bodyOverflow: document.body.style.overflow,
  }));
  check(
    'lightbox: Enter on focused image opens dialog with focus on close button',
    lightboxOpen.dialogRole === 'dialog' &&
      lightboxOpen.ariaModal === 'true' &&
      lightboxOpen.ariaLabel === '图片预览' &&
      lightboxOpen.imageSrc === '/demo-landscape.svg' &&
      lightboxOpen.activeIsClose &&
      lightboxOpen.bodyOverflow === 'hidden',
    JSON.stringify(lightboxOpen),
  );
  await snap(page, 'desktop-1440-light-box.png');
  await page.keyboard.press('Escape');
  await page.waitForSelector('[data-md-lightbox]', { state: 'detached' });
  const afterEscape = await page.evaluate(() => ({
    activeTag: document.activeElement?.tagName,
    activeClass: document.activeElement?.className,
    bodyOverflow: document.body.style.overflow,
  }));
  check(
    'lightbox: Escape closes, restores focus to image and unlocks scroll',
    afterEscape.activeTag === 'IMG' &&
      String(afterEscape.activeClass).includes('md-image') &&
      afterEscape.bodyOverflow === '',
    JSON.stringify(afterEscape),
  );

  /* theme toggle */
  await page.locator('[data-testid="theme-toggle"]').click();
  await page.waitForFunction(
    () =>
      document.documentElement.getAttribute('data-theme') === 'dark' &&
      document.querySelector('.md-reader')?.getAttribute('data-md-theme') === 'dark' &&
      document.querySelector('.md-mermaid')?.getAttribute('data-md-mermaid-state') === 'ready',
    null,
    { timeout: 20000 },
  );
  await page.waitForTimeout(300);
  const darkFacts = await page.evaluate(() => ({
    htmlTheme: document.documentElement.getAttribute('data-theme'),
    readerTheme: document.querySelector('.md-reader')?.getAttribute('data-md-theme'),
    codeBackground: getComputedStyle(
      document.querySelector('.md-code[data-lang="ts"]'),
    ).backgroundColor,
    keywordColor: getComputedStyle(document.querySelector('.md-code[data-lang="ts"] .hljs-keyword')).color,
    iframeCount: document.querySelectorAll('.md-mermaid iframe').length,
    srcdocLength: document.querySelector('iframe.md-mermaid-frame')?.getAttribute('srcdoc')?.length ?? 0,
    mermaidState: document.querySelector('.md-mermaid')?.getAttribute('data-md-mermaid-state'),
  }));
  check(
    'theme: dark mode updates html, reader, computed code palette and re-renders mermaid',
    darkFacts.htmlTheme === 'dark' &&
      darkFacts.readerTheme === 'dark' &&
      darkFacts.codeBackground === 'rgb(29, 23, 48)' &&
      darkFacts.keywordColor === 'rgb(207, 186, 255)' &&
      darkFacts.mermaidState === 'ready' &&
      darkFacts.iframeCount === 1 &&
      darkFacts.srcdocLength > 500,
    JSON.stringify(darkFacts),
  );
  await snap(page, 'desktop-1440-dark-full.png', { fullPage: true });
  await snap(page, 'desktop-1440-dark-viewport.png');

  /* locale switch */
  await page.locator('[data-testid="locale-select"]').selectOption('en');
  await page.waitForFunction(
    () =>
      document.querySelector('.md-code [data-md-copy]')?.getAttribute('aria-label') ===
        'Copy code' &&
      document.querySelector('.md-table-scroll')?.getAttribute('aria-label') === 'Table',
    null,
    { timeout: 10000 },
  );
  await page.waitForFunction(
    () => document.querySelector('.md-mermaid')?.getAttribute('data-md-mermaid-state') === 'ready',
    null,
    { timeout: 20000 },
  );
  const enFacts = await page.evaluate(() => ({
    copy: document.querySelector('.md-code [data-md-copy]')?.getAttribute('aria-label'),
    table: document.querySelector('.md-table-scroll')?.getAttribute('aria-label'),
    image: document.querySelector('img.md-image')?.getAttribute('aria-label'),
    mermaid: document.querySelector('.md-mermaid-source summary')?.textContent,
    frameTitle: document.querySelector('iframe.md-mermaid-frame')?.getAttribute('title'),
  }));
  check(
    'locale: English labels applied across copy/table/image/mermaid',
    enFacts.copy === 'Copy code' &&
      enFacts.table === 'Table' &&
      enFacts.image === 'Zoom image: 紫暮海边示例插画' &&
      enFacts.mermaid === 'View diagram source' &&
      enFacts.frameTitle === 'Mermaid diagram',
    JSON.stringify(enFacts),
  );

  await page.locator('[data-testid="locale-select"]').selectOption('ja');
  await page.waitForFunction(
    () =>
      document.querySelector('.md-code [data-md-copy]')?.getAttribute('aria-label') ===
        'コードをコピー' &&
      document.querySelector('.md-table-scroll')?.getAttribute('aria-label') === '表',
    null,
    { timeout: 10000 },
  );
  const jaFacts = await page.evaluate(() => ({
    copy: document.querySelector('.md-code [data-md-copy]')?.getAttribute('aria-label'),
    table: document.querySelector('.md-table-scroll')?.getAttribute('aria-label'),
    image: document.querySelector('img.md-image')?.getAttribute('aria-label'),
    mermaid: document.querySelector('.md-mermaid-source summary')?.textContent,
  }));
  check(
    'locale: Japanese labels applied across copy/table/image/mermaid',
    jaFacts.copy === 'コードをコピー' &&
      jaFacts.table === '表' &&
      jaFacts.image === '画像を拡大：紫暮海边示例插画' &&
      jaFacts.mermaid === '図のソースを表示',
    JSON.stringify(jaFacts),
  );

  await page.locator('[data-testid="locale-select"]').selectOption('zh-CN');
  await page.waitForFunction(
    () =>
      document.querySelector('.md-code [data-md-copy]')?.getAttribute('aria-label') === '复制代码' &&
      document.querySelector('img.md-image')?.getAttribute('aria-label') ===
        '放大图片：紫暮海边示例插画',
    null,
    { timeout: 10000 },
  );
  await snap(page, 'desktop-1440-dark-en-top.png', { clip: { x: 0, y: 0, width: 1440, height: 500 } });

  /* preview isolation with hostile markdown */
  const previewSource = [
    '# 预览隔离',
    '',
    '[外部链接](https://example.invalid/page)',
    '',
    '[锚点链接](#预览目标)',
    '',
    '![远程图片](https://example.invalid/remote.png)',
    '',
    '![本地图片](/demo-landscape.svg)',
    '',
    '## 预览目标',
    '',
    '```ts',
    'const previewValue: number = 7;',
    '```',
    '',
    '$e^{i\\pi} + 1 = 0$',
    '',
    '```mermaid',
    '%%{init: {"securityLevel":"loose","flowchart":{"htmlLabels":true}}}%%',
    'flowchart LR',
    'A[预览开始] --> B["<img src=\'https://example.invalid/x.png\' onerror=\'window.__xss=2\'>"]',
    'click A "https://example.invalid/click"',
    '```',
  ].join('\n');
  // Enable preview BEFORE the hostile source is rendered, like the admin
  // editor does, so no remote image can ever become an <img> request.
  await page.locator('[data-testid="preview-toggle"]').check();
  await page.waitForFunction(
    () => document.querySelector('.md-reader')?.getAttribute('data-md-preview') === 'true',
    null,
    { timeout: 10000 },
  );
  await page.fill('[data-testid="source-input"]', previewSource);
  await page.waitForFunction(
    () =>
      document.querySelector('.md-reader')?.getAttribute('data-md-preview') === 'true' &&
      document.querySelector('.md-content')?.textContent?.includes('预览隔离') &&
      document.querySelector('.md-code')?.getAttribute('data-md-highlighted') === 'true' &&
      document.querySelector('[data-md-math]')?.getAttribute('data-md-math-state') === 'ready' &&
      ['ready', 'error'].includes(
        document.querySelector('.md-mermaid')?.getAttribute('data-md-mermaid-state') ?? '',
      ),
    null,
    { timeout: 25000 },
  );
  await page.waitForTimeout(600);
  const previewFacts = await page.evaluate(() => ({
    previewAttr: document.querySelector('.md-reader')?.getAttribute('data-md-preview'),
    hrefCount: document.querySelectorAll('.md-reader a[href]').length,
    inertLinks: Array.from(document.querySelectorAll('.md-reader a.md-link--inert')).map((a) => ({
      href: a.getAttribute('href'),
      inert: a.getAttribute('data-md-inert-link'),
      disabled: a.getAttribute('aria-disabled'),
    })),
    blockedImage: document.querySelector('.md-image-blocked')?.textContent,
    remoteImgCount: document.querySelectorAll('.md-reader img[src*="example.invalid"]').length,
    localImageSrc: document.querySelector('.md-reader img.md-image')?.getAttribute('src'),
    localImageLoaded: (() => {
      const image = document.querySelector('.md-reader img.md-image');
      return image instanceof HTMLImageElement && image.complete && image.naturalWidth > 0;
    })(),
    codeHighlighted: document.querySelector('.md-code')?.getAttribute('data-md-highlighted'),
    mathState: document.querySelector('[data-md-math]')?.getAttribute('data-md-math-state'),
    mermaidState: document.querySelector('.md-mermaid')?.getAttribute('data-md-mermaid-state'),
    mermaidSrcdoc: document.querySelector('iframe.md-mermaid-frame')?.getAttribute('srcdoc') ?? '',
    iframeSandbox: document.querySelector('iframe.md-mermaid-frame')?.getAttribute('sandbox') ?? null,
    originalSource: document.querySelector('.md-mermaid-source code')?.textContent ?? '',
    xss: window.__xss ?? null,
    url: location.href,
  }));
  check(
    'preview: no navigable anchors and inert links carry safe href data',
    previewFacts.previewAttr === 'true' &&
      previewFacts.hrefCount === 0 &&
      previewFacts.inertLinks.length === 2 &&
      previewFacts.inertLinks.every(
        (link) =>
          link.href === null &&
          link.disabled === 'true' &&
          typeof link.inert === 'string' &&
          link.inert.length > 0,
      ),
    JSON.stringify(previewFacts.inertLinks),
  );
  const previewUrlBefore = page.url();
  await page.locator('.md-reader a.md-link--inert').first().click();
  await page.waitForTimeout(150);
  const previewUrlAfter = page.url();
  check(
    'preview: clicking inert link does not navigate',
    previewUrlAfter === previewUrlBefore,
    `${previewUrlBefore} -> ${previewUrlAfter}`,
  );
  check(
    'preview: remote image blocked, local image still loaded',
    previewFacts.blockedImage === '预览模式不加载外部图片：远程图片' &&
      previewFacts.remoteImgCount === 0 &&
      previewFacts.localImageSrc === '/demo-landscape.svg' &&
      previewFacts.localImageLoaded,
    JSON.stringify({
      blocked: previewFacts.blockedImage,
      remote: previewFacts.remoteImgCount,
      local: previewFacts.localImageSrc,
      loaded: previewFacts.localImageLoaded,
    }),
  );
  check(
    'preview: local code and math still render without external resources',
    previewFacts.codeHighlighted === 'true' && previewFacts.mathState === 'ready',
    JSON.stringify({ code: previewFacts.codeHighlighted, math: previewFacts.mathState }),
  );
  check(
    'preview: mermaid isolation blocks directives, scripts, handlers and external URLs',
    (previewFacts.mermaidState === 'ready' || previewFacts.mermaidState === 'error') &&
      (previewFacts.iframeSandbox === null || previewFacts.iframeSandbox === '') &&
      !previewFacts.mermaidSrcdoc.includes('securityLevel') &&
      !previewFacts.mermaidSrcdoc.includes('<script') &&
      !previewFacts.mermaidSrcdoc.includes('onerror') &&
      !previewFacts.mermaidSrcdoc.includes('example.invalid') &&
      previewFacts.originalSource.includes('%%{init:'),
    JSON.stringify({
      state: previewFacts.mermaidState,
      sandbox: previewFacts.iframeSandbox,
      srcdocHasEvil: previewFacts.mermaidSrcdoc.includes('example.invalid'),
    }),
  );
  const externalRequestsAfterPreview = externalAttempts.filter((url) =>
    url.includes('example.invalid'),
  );
  check(
    'preview: zero external network attempts to example.invalid',
    externalRequestsAfterPreview.length === 0,
    externalRequestsAfterPreview.join(', '),
  );
  await snap(page, 'desktop-1440-preview-full.png', { fullPage: true });

  /* raw HTML and dangerous protocol payloads */
  const hostileSource = [
    '# 恶意输入测试',
    '',
    '<script>window.__xss = "raw-script"</script>',
    '',
    '<img src="x" onerror="window.__xss = \'raw-img\'">',
    '',
    '<iframe src="https://example.invalid/frame"></iframe>',
    '',
    '[js](javascript:window.__xss="js-link")',
    '',
    '[entity](java&#115;cript:alert(1))',
    '',
    '[data](data:text/html,<script>alert(1)</script>)',
    '',
    '![jsImage](javascript:alert(1))',
    '',
    '![svgImage](data:image/svg+xml;base64,PHN2Zy8+)',
    '',
    '<svg onload="window.__xss = \'svg\'"></svg>',
  ].join('\n');
  await page.fill('[data-testid="source-input"]', hostileSource);
  await page.waitForFunction(
    () => document.querySelector('.md-content')?.textContent?.includes('恶意输入测试'),
    null,
    { timeout: 10000 },
  );
  await page.waitForTimeout(400);
  const hostileFacts = await page.evaluate(() => ({
    scriptCount: document.querySelectorAll('.md-content script').length,
    iframeCount: document.querySelectorAll('.md-content iframe').length,
    imageCount: document.querySelectorAll('.md-content img').length,
    svgCount: document.querySelectorAll('.md-content svg').length,
    hrefs: Array.from(document.querySelectorAll('.md-content a[href]')).map((a) =>
      a.getAttribute('href'),
    ),
    eventAttrCount: Array.from(document.querySelectorAll('.md-content *')).filter((el) =>
      Array.from(el.attributes).some((attr) => /^on/i.test(attr.name)),
    ).length,
    hasLiteralScript: document.querySelector('.md-content')?.textContent?.includes('<script>window.__xss = "raw-script"</script>'),
    hasLiteralJsLink: document.querySelector('.md-content')?.textContent?.includes('javascript:window.__xss'),
    xss: window.__xss ?? null,
  }));
  check(
    'security: raw HTML never becomes elements and window.__xss stays undefined',
    hostileFacts.scriptCount === 0 &&
      hostileFacts.iframeCount === 0 &&
      hostileFacts.imageCount === 0 &&
      hostileFacts.svgCount === 0 &&
      hostileFacts.eventAttrCount === 0 &&
      hostileFacts.hrefs.length === 0 &&
      hostileFacts.xss === null &&
      hostileFacts.hasLiteralScript &&
      hostileFacts.hasLiteralJsLink,
    JSON.stringify(hostileFacts),
  );
  check(
    'security: no external requests from hostile markdown',
    !externalAttempts.some((url) => url.includes('example.invalid')),
    externalAttempts.join(', '),
  );

  /* KaTeX trust commands fall back to source without requests */
  await page.fill(
    '[data-testid="source-input"]',
    '公式测试：$\\href{https://example.invalid/x}{click}$ 与 $\\includegraphics{https://example.invalid/a.png}$',
  );
  await page.waitForFunction(
    () => {
      const nodes = Array.from(document.querySelectorAll('[data-md-math]'));
      return nodes.length === 2 && nodes.every((node) => node.getAttribute('data-md-math-state') === 'error');
    },
    null,
    { timeout: 15000 },
  );
  const mathFacts = await page.evaluate(() => ({
    notes: Array.from(document.querySelectorAll('.md-math-note')).map((n) => n.textContent),
    fallbacks: Array.from(document.querySelectorAll('.md-math-fallback')).map((n) => n.textContent),
    anchors: document.querySelectorAll('.md-content a[href]').length,
    images: document.querySelectorAll('.md-content img').length,
    katexErrorSpans: document.querySelectorAll('.md-reader .katex').length,
  }));
  check(
    'security: trust-dependent KaTeX commands degrade to readable source',
    mathFacts.notes.length === 2 &&
      mathFacts.notes.every((note) => note === '公式渲染失败，已显示源码') &&
      mathFacts.fallbacks.some((text) => text.includes('\\href{https://example.invalid/x}')) &&
      mathFacts.fallbacks.some((text) => text.includes('\\includegraphics{https://example.invalid/a.png}')) &&
      mathFacts.anchors === 0 &&
      mathFacts.images === 0 &&
      mathFacts.katexErrorSpans === 0,
    JSON.stringify(mathFacts),
  );
  check(
    'security: KaTeX fallback causes no external requests',
    !externalAttempts.some((url) => url.includes('example.invalid')),
    externalAttempts.join(', '),
  );

  /* preview screenshot with the standard sample */
  await page.fill('[data-testid="source-input"]', '');
  await page.locator('[data-testid="theme-toggle"]').click();
  await page.waitForFunction(
    () => document.documentElement.getAttribute('data-theme') === 'light',
    null,
    { timeout: 5000 },
  );
  await page.locator('.demo-button', { hasText: '重置示例' }).click();
  await page.waitForFunction(
    () =>
      document.querySelector('.md-reader .md-content')?.textContent?.includes('你好，世界') &&
      document.querySelectorAll('.md-reader a[href]').length === 0,
    null,
    { timeout: 15000 },
  );
  await page.waitForFunction(
    () => document.querySelector('.md-mermaid')?.getAttribute('data-md-mermaid-state') === 'ready',
    null,
    { timeout: 20000 },
  );
  await snap(page, 'desktop-1440-preview-sample.png', { fullPage: true });

  /* toggle preview off again and confirm links restore */
  await page.locator('[data-testid="preview-toggle"]').uncheck();
  await page.waitForFunction(
    () =>
      document.querySelector('.md-reader')?.getAttribute('data-md-preview') === null &&
      document.querySelectorAll('.md-reader a[href]').length >= 2,
    null,
    { timeout: 10000 },
  );
  check('preview: toggling off restores navigable links', true);

  check('full: no page errors', full.pageErrors.length === 0, full.pageErrors.join(' | '));
  check(
    'full: no unexpected console errors',
    full.consoleErrors.length === 0,
    full.consoleErrors.join(' | '),
  );
  await page.close();

  /* ------------------------------- mobile ------------------------------- */
  const mobile = await openPage();
  const mobilePage = mobile.page;
  await mobilePage.setViewportSize({ width: 390, height: 844 });
  await mobilePage.goto(`${baseUrl}/?mode=full`, { waitUntil: 'networkidle' });
  await mobilePage.waitForFunction(
    () => {
      const mermaid = document.querySelector('.md-mermaid');
      const code = document.querySelector('.md-code');
      const math = document.querySelector('[data-md-math]');
      return (
        mermaid?.getAttribute('data-md-mermaid-state') === 'ready' &&
        code?.getAttribute('data-md-highlighted') === 'true' &&
        math?.getAttribute('data-md-math-state') === 'ready'
      );
    },
    null,
    { timeout: 30000 },
  );
  await mobilePage.waitForTimeout(400);
  const mobileFacts = await mobilePage.evaluate(() => ({
    viewportWidth: window.innerWidth,
    scrollWidth: document.documentElement.scrollWidth,
    bodyScrollWidth: document.body.scrollWidth,
    tableOverflow: (() => {
      const region = document.querySelector('.md-table-scroll');
      return region ? getComputedStyle(region).overflowX : null;
    })(),
    readerWidth: document.querySelector('.md-reader')?.getBoundingClientRect().width ?? 0,
    codePreOverflow: (() => {
      const pre = document.querySelector('.md-pre');
      return pre ? getComputedStyle(pre).overflowX : null;
    })(),
  }));
  check(
    'mobile 390: no horizontal page overflow and scroll containers are set',
    mobileFacts.scrollWidth <= mobileFacts.viewportWidth + 1 &&
      mobileFacts.bodyScrollWidth <= mobileFacts.viewportWidth + 1 &&
      mobileFacts.tableOverflow === 'auto' &&
      mobileFacts.codePreOverflow === 'auto' &&
      mobileFacts.readerWidth > 200,
    JSON.stringify(mobileFacts),
  );
  await snap(mobilePage, 'mobile-390-light-full.png', { fullPage: true });
  await snap(mobilePage, 'mobile-390-light-viewport.png');
  check('mobile: no page errors', mobile.pageErrors.length === 0, mobile.pageErrors.join(' | '));
  check(
    'mobile: no unexpected console errors',
    mobile.consoleErrors.length === 0,
    mobile.consoleErrors.join(' | '),
  );
  await mobilePage.close();

  check(
    'network: zero external requests attempted across the whole run',
    externalAttempts.length === 0,
    externalAttempts.join(', '),
  );
} finally {
  await browser.close();
  await new Promise((resolveClose) => server.close(resolveClose));
}

const failures = checks.filter((entry) => !entry.ok);
const report = {
  generatedAt: new Date().toISOString(),
  packageRoot,
  evidenceDir,
  browserPath,
  baseUrl,
  total: checks.length,
  passed: checks.length - failures.length,
  failed: failures.length,
  checks,
  lazyLoading: lazyReport,
  externalAttempts,
  screenshots,
};
const reportPath = join(evidenceDir, 'verify-report.json');
writeFileSync(reportPath, `${JSON.stringify(report, null, 2)}\n`, 'utf8');
console.log(`\n${report.passed}/${report.total} checks passed; report: ${reportPath}`);
if (screenshots.length > 0) console.log(`Screenshots: ${screenshots.join(', ')}`);
if (failures.length > 0) {
  console.error(`\n${failures.length} check(s) failed:`);
  for (const failure of failures) console.error(` - ${failure.name}: ${failure.detail}`);
  process.exitCode = 1;
}
