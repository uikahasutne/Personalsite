import { MAX_MARKDOWN_CHARS } from './constants'

export type MarkdownImportFailure = 'read' | 'encoding' | 'tooLarge'

export class MarkdownImportError extends Error {
  readonly reason: MarkdownImportFailure

  constructor(reason: MarkdownImportFailure) {
    super(`Markdown import failed: ${reason}`)
    this.name = 'MarkdownImportError'
    this.reason = reason
  }
}

function countCodePoints(value: string): number {
  let count = 0
  for (const _char of value) count += 1
  return count
}

/** Build a safe download name from the article slug, falling back to its title. */
export function markdownFilename(slug: string, title: string, fallback: string): string {
  const source = (slug.trim() || title.trim() || fallback).slice(0, 160)
  const cleaned = source
    // eslint-disable-next-line no-control-regex
    .replace(/[\\/:*?"<>|\u0000-\u001f\u007f]+/g, '-')
    .replace(/\s+/g, '-')
    .replace(/-+/g, '-')
    .replace(/^[-.]+|[-.]+$/g, '')
    .slice(0, 80)
  return `${cleaned || fallback}.md`
}

/**
 * Read a Markdown file as UTF-8 without trimming or normalizing line endings.
 * Invalid UTF-8 sequences are rejected so the existing body is never silently corrupted.
 */
export async function readMarkdownFile(file: File): Promise<string> {
  let buffer: ArrayBuffer
  try {
    buffer = await file.arrayBuffer()
  } catch {
    throw new MarkdownImportError('read')
  }

  let text: string
  try {
    text = new TextDecoder('utf-8', { fatal: true }).decode(buffer)
  } catch {
    throw new MarkdownImportError('encoding')
  }

  if (countCodePoints(text) > MAX_MARKDOWN_CHARS) {
    throw new MarkdownImportError('tooLarge')
  }
  return text
}

/** Export the exact Markdown source as UTF-8 bytes without trimming or normalization. */
export function downloadMarkdownFile(filename: string, content: string): void {
  const blob = new Blob([content], { type: 'text/markdown;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = filename
  anchor.rel = 'noopener'
  anchor.style.display = 'none'
  document.body.appendChild(anchor)
  anchor.click()
  anchor.remove()
  window.setTimeout(() => URL.revokeObjectURL(url), 1000)
}

export function formatFileSize(bytes: number): string {
  if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(2)} MiB`
  if (bytes >= 1024) return `${(bytes / 1024).toFixed(1)} KiB`
  return `${bytes} B`
}
