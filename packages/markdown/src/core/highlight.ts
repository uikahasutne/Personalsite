import type { HLJSApi, LanguageFn } from 'highlight.js';

type LanguageLoader = () => Promise<{ default: LanguageFn }>;

/**
 * Every language is a separate dynamic import so the browser only downloads
 * the grammars actually used by code fences in the current document.
 */
const languageLoaders: Record<string, LanguageLoader> = {
  bash: () => import('highlight.js/lib/languages/bash'),
  c: () => import('highlight.js/lib/languages/c'),
  cpp: () => import('highlight.js/lib/languages/cpp'),
  csharp: () => import('highlight.js/lib/languages/csharp'),
  css: () => import('highlight.js/lib/languages/css'),
  dart: () => import('highlight.js/lib/languages/dart'),
  diff: () => import('highlight.js/lib/languages/diff'),
  dockerfile: () => import('highlight.js/lib/languages/dockerfile'),
  go: () => import('highlight.js/lib/languages/go'),
  graphql: () => import('highlight.js/lib/languages/graphql'),
  ini: () => import('highlight.js/lib/languages/ini'),
  java: () => import('highlight.js/lib/languages/java'),
  javascript: () => import('highlight.js/lib/languages/javascript'),
  json: () => import('highlight.js/lib/languages/json'),
  kotlin: () => import('highlight.js/lib/languages/kotlin'),
  latex: () => import('highlight.js/lib/languages/latex'),
  less: () => import('highlight.js/lib/languages/less'),
  lua: () => import('highlight.js/lib/languages/lua'),
  makefile: () => import('highlight.js/lib/languages/makefile'),
  markdown: () => import('highlight.js/lib/languages/markdown'),
  nginx: () => import('highlight.js/lib/languages/nginx'),
  objectivec: () => import('highlight.js/lib/languages/objectivec'),
  perl: () => import('highlight.js/lib/languages/perl'),
  php: () => import('highlight.js/lib/languages/php'),
  powershell: () => import('highlight.js/lib/languages/powershell'),
  properties: () => import('highlight.js/lib/languages/properties'),
  protobuf: () => import('highlight.js/lib/languages/protobuf'),
  python: () => import('highlight.js/lib/languages/python'),
  r: () => import('highlight.js/lib/languages/r'),
  ruby: () => import('highlight.js/lib/languages/ruby'),
  rust: () => import('highlight.js/lib/languages/rust'),
  scala: () => import('highlight.js/lib/languages/scala'),
  scss: () => import('highlight.js/lib/languages/scss'),
  sql: () => import('highlight.js/lib/languages/sql'),
  swift: () => import('highlight.js/lib/languages/swift'),
  typescript: () => import('highlight.js/lib/languages/typescript'),
  xml: () => import('highlight.js/lib/languages/xml'),
  yaml: () => import('highlight.js/lib/languages/yaml'),
};

const languageAliases: Record<string, string> = {
  bash: 'bash',
  sh: 'bash',
  shell: 'bash',
  zsh: 'bash',
  console: 'bash',
  c: 'c',
  h: 'c',
  cpp: 'cpp',
  'c++': 'cpp',
  cc: 'cpp',
  cxx: 'cpp',
  hpp: 'cpp',
  csharp: 'csharp',
  cs: 'csharp',
  'c#': 'csharp',
  css: 'css',
  dart: 'dart',
  diff: 'diff',
  patch: 'diff',
  dockerfile: 'dockerfile',
  docker: 'dockerfile',
  go: 'go',
  golang: 'go',
  graphql: 'graphql',
  gql: 'graphql',
  ini: 'ini',
  toml: 'ini',
  conf: 'ini',
  java: 'java',
  javascript: 'javascript',
  js: 'javascript',
  mjs: 'javascript',
  cjs: 'javascript',
  jsx: 'javascript',
  json: 'json',
  jsonc: 'json',
  kotlin: 'kotlin',
  kt: 'kotlin',
  latex: 'latex',
  tex: 'latex',
  less: 'less',
  lua: 'lua',
  makefile: 'makefile',
  make: 'makefile',
  markdown: 'markdown',
  md: 'markdown',
  nginx: 'nginx',
  objectivec: 'objectivec',
  objc: 'objectivec',
  perl: 'perl',
  php: 'php',
  powershell: 'powershell',
  ps1: 'powershell',
  pwsh: 'powershell',
  properties: 'properties',
  protobuf: 'protobuf',
  proto: 'protobuf',
  python: 'python',
  py: 'python',
  r: 'r',
  ruby: 'ruby',
  rb: 'ruby',
  rust: 'rust',
  rs: 'rust',
  scala: 'scala',
  scss: 'scss',
  sql: 'sql',
  mysql: 'sql',
  swift: 'swift',
  typescript: 'typescript',
  ts: 'typescript',
  tsx: 'typescript',
  xml: 'xml',
  html: 'xml',
  xhtml: 'xml',
  svg: 'xml',
  vue: 'xml',
  yaml: 'yaml',
  yml: 'yaml',
};

/** Very large code blocks stay escaped plain text to keep rendering responsive. */
export const MAX_HIGHLIGHT_LENGTH = 100000;

let corePromise: Promise<HLJSApi> | null = null;
const loadedLanguages = new Map<string, Promise<LanguageFn>>();

export function resolveHighlightLanguage(language: string | null | undefined): string | null {
  if (!language) return null;
  const normalized = language.trim().toLowerCase();
  if (!normalized) return null;
  const mapped = languageAliases[normalized];
  if (!mapped) return null;
  return Object.hasOwn(languageLoaders, mapped) ? mapped : null;
}

function loadCore(): Promise<HLJSApi> {
  if (!corePromise) {
    corePromise = import('highlight.js/lib/core')
      .then((module) => module.default)
      .catch((error: unknown) => {
        corePromise = null;
        throw error;
      });
  }
  return corePromise;
}

function loadLanguage(hljs: HLJSApi, name: string): Promise<void> {
  if (hljs.getLanguage(name)) return Promise.resolve();
  const loader = languageLoaders[name];
  if (!loader) return Promise.resolve();
  let pending = loadedLanguages.get(name);
  if (!pending) {
    pending = loader()
      .then((module) => module.default)
      .catch((error: unknown) => {
        loadedLanguages.delete(name);
        throw error;
      });
    loadedLanguages.set(name, pending);
  }
  return pending.then((language) => {
    if (!hljs.getLanguage(name)) hljs.registerLanguage(name, language);
  });
}

/**
 * Highlight code with a lazily loaded grammar.
 * Returns null when the language is unsupported/unavailable so the caller can
 * keep the already-escaped plain source. Never throws.
 */
export async function highlightCode(code: string, language: string | null): Promise<string | null> {
  if (code.length > MAX_HIGHLIGHT_LENGTH) return null;
  const name = resolveHighlightLanguage(language);
  if (!name) return null;
  try {
    const hljs = await loadCore();
    await loadLanguage(hljs, name);
    return hljs.highlight(code, { language: name, ignoreIllegals: true }).value;
  } catch {
    return null;
  }
}
