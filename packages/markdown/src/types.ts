/** Locales supported by the built-in interface copy. */
export type MarkdownLocale = 'zh-CN' | 'en' | 'ja';

/** One entry of the table of contents emitted by MarkdownReader. */
export interface TocEntry {
  /** Stable, document-unique heading id (also used as the heading element id). */
  id: string;
  /** Plain text of the heading. */
  text: string;
  /** Heading level, 1 through 6. */
  level: number;
}

/** Public props contract of the MarkdownReader component (docs/CORE.md). */
export interface MarkdownReaderProps {
  /** Raw Markdown source. Always rendered as text/markdown, never as raw HTML. */
  source: string;
  /** Interface copy locale. Defaults to 'zh-CN'. */
  locale?: MarkdownLocale;
  /**
   * Preview mode for editor live previews: links become inert, remote images
   * and other active external resource requests are blocked, and page
   * navigation is never changed.
   */
  preview?: boolean;
}

/** Events emitted by MarkdownReader. */
export interface MarkdownReaderEmits {
  (event: 'toc', toc: TocEntry[]): void;
}
