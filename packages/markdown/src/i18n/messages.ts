import type { MarkdownLocale } from '../types';

export interface Messages {
  copyCode: string;
  copied: string;
  copyFailed: string;
  codeBlockLabel: string;
  plainText: string;
  tableLabel: string;
  mermaidLabel: string;
  mermaidLoading: string;
  mermaidFailed: string;
  mermaidTooLarge: string;
  mermaidTimeout: string;
  mermaidFrameTitle: string;
  mermaidSourceSummary: string;
  mathFailed: string;
  mathTooLarge: string;
  imageZoomOpen: string;
  imageZoomOpenAlt: string;
  imageZoomDialog: string;
  imageZoomClose: string;
  imageBlockedRemote: string;
  imageBlockedRemoteNoAlt: string;
  imageBlockedUnsafe: string;
  imageBlockedUnsafeNoAlt: string;
  linkInertTitle: string;
}

const zhCN: Messages = {
  copyCode: '复制代码',
  copied: '已复制',
  copyFailed: '复制失败',
  codeBlockLabel: '代码块',
  plainText: '纯文本',
  tableLabel: '表格',
  mermaidLabel: 'Mermaid 图表',
  mermaidLoading: '图表渲染中…',
  mermaidFailed: '图表渲染失败，已显示源码',
  mermaidTooLarge: '图表过于复杂或过长，已降级为源码',
  mermaidTimeout: '图表渲染超时，已显示源码',
  mermaidFrameTitle: 'Mermaid 图表',
  mermaidSourceSummary: '查看图表源码',
  mathFailed: '公式渲染失败，已显示源码',
  mathTooLarge: '公式过于复杂，已显示源码',
  imageZoomOpen: '放大图片',
  imageZoomOpenAlt: '放大图片：{alt}',
  imageZoomDialog: '图片预览',
  imageZoomClose: '关闭图片预览',
  imageBlockedRemote: '预览模式不加载外部图片：{alt}',
  imageBlockedRemoteNoAlt: '预览模式不加载外部图片',
  imageBlockedUnsafe: '图片地址不安全，已拦截：{alt}',
  imageBlockedUnsafeNoAlt: '图片地址不安全，已拦截',
  linkInertTitle: '预览模式不跳转：{href}',
};

const en: Messages = {
  copyCode: 'Copy code',
  copied: 'Copied',
  copyFailed: 'Copy failed',
  codeBlockLabel: 'Code block',
  plainText: 'Plain text',
  tableLabel: 'Table',
  mermaidLabel: 'Mermaid diagram',
  mermaidLoading: 'Rendering diagram…',
  mermaidFailed: 'Diagram failed to render; showing the source',
  mermaidTooLarge: 'Diagram is too large or complex; showing the source instead',
  mermaidTimeout: 'Diagram rendering timed out; showing the source',
  mermaidFrameTitle: 'Mermaid diagram',
  mermaidSourceSummary: 'View diagram source',
  mathFailed: 'Formula failed to render; showing the source',
  mathTooLarge: 'Formula is too complex; showing the source',
  imageZoomOpen: 'Zoom image',
  imageZoomOpenAlt: 'Zoom image: {alt}',
  imageZoomDialog: 'Image preview',
  imageZoomClose: 'Close image preview',
  imageBlockedRemote: 'External image not loaded in preview: {alt}',
  imageBlockedRemoteNoAlt: 'External image not loaded in preview',
  imageBlockedUnsafe: 'Unsafe image address blocked: {alt}',
  imageBlockedUnsafeNoAlt: 'Unsafe image address blocked',
  linkInertTitle: 'Links do not navigate in preview: {href}',
};

const ja: Messages = {
  copyCode: 'コードをコピー',
  copied: 'コピーしました',
  copyFailed: 'コピーに失敗しました',
  codeBlockLabel: 'コードブロック',
  plainText: 'プレーンテキスト',
  tableLabel: '表',
  mermaidLabel: 'Mermaid 図',
  mermaidLoading: '図を描画しています…',
  mermaidFailed: '図の描画に失敗したため、ソースを表示しています',
  mermaidTooLarge: '図が大きすぎるか複雑すぎるため、ソースを表示しています',
  mermaidTimeout: '図の描画がタイムアウトしたため、ソースを表示しています',
  mermaidFrameTitle: 'Mermaid 図',
  mermaidSourceSummary: '図のソースを表示',
  mathFailed: '数式の描画に失敗したため、ソースを表示しています',
  mathTooLarge: '数式が複雑すぎるため、ソースを表示しています',
  imageZoomOpen: '画像を拡大',
  imageZoomOpenAlt: '画像を拡大：{alt}',
  imageZoomDialog: '画像プレビュー',
  imageZoomClose: '画像プレビューを閉じる',
  imageBlockedRemote: 'プレビューでは外部画像を読み込みません：{alt}',
  imageBlockedRemoteNoAlt: 'プレビューでは外部画像を読み込みません',
  imageBlockedUnsafe: '安全でない画像アドレスをブロックしました：{alt}',
  imageBlockedUnsafeNoAlt: '安全でない画像アドレスをブロックしました',
  linkInertTitle: 'プレビューではリンクに移動しません：{href}',
};

const catalogs: Record<MarkdownLocale, Messages> = {
  'zh-CN': zhCN,
  en,
  ja,
};

export function resolveLocale(locale: string | undefined): MarkdownLocale {
  return locale === 'en' || locale === 'ja' || locale === 'zh-CN' ? locale : 'zh-CN';
}

export function getMessages(locale: MarkdownLocale | undefined): Messages {
  return catalogs[resolveLocale(locale)];
}

export function interpolate(template: string, params: Record<string, string | number>): string {
  return template.replace(/\{(\w+)\}/g, (match, name: string) => {
    const value = params[name];
    return value === undefined ? match : String(value);
  });
}
