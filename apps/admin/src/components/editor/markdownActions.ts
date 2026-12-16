export type FormatAction =
  | 'bold'
  | 'italic'
  | 'heading'
  | 'quote'
  | 'inlineCode'
  | 'codeBlock'
  | 'link'
  | 'ul'
  | 'ol'
  | 'task'
  | 'rule'
  | 'table'

export interface TextEditResult {
  value: string
  selectionStart: number
  selectionEnd: number
}

export interface MarkdownActionOptions {
  /** Placeholder text inserted when a link is created without a selection. */
  linkText?: string
  /** Header cells for the inserted table template. */
  tableHeader?: [string, string]
}

const HEADING_RE = /^#{1,6}\s+/
const QUOTE_RE = /^>\s?/
const UL_RE = /^[-*+]\s+/
const OL_RE = /^\d+\.\s+/
const TASK_RE = /^- \[[ xX]\]\s+/

function clamp(value: string, index: number): number {
  if (!Number.isFinite(index)) return value.length
  return Math.max(0, Math.min(index, value.length))
}

function getLineRange(value: string, start: number, end: number): { from: number; to: number } {
  const from = start <= 0 ? 0 : value.lastIndexOf('\n', start - 1) + 1
  const effectiveEnd = end > start && value[end - 1] === '\n' ? end - 1 : end
  const newline = value.indexOf('\n', effectiveEnd)
  return { from, to: newline === -1 ? value.length : newline }
}

function transformLines(
  value: string,
  start: number,
  end: number,
  transform: (lines: string[]) => string[],
): TextEditResult {
  const { from, to } = getLineRange(value, start, end)
  const original = value.slice(from, to)
  const next = transform(original.split('\n')).join('\n')
  const out = value.slice(0, from) + next + value.slice(to)
  if (start === end) {
    const delta = next.length - original.length
    const position = Math.max(from, Math.min(from + next.length, start + delta))
    return { value: out, selectionStart: position, selectionEnd: position }
  }
  return { value: out, selectionStart: from, selectionEnd: from + next.length }
}

function wrapInline(
  value: string,
  start: number,
  end: number,
  marker: string,
): TextEditResult {
  const selected = value.slice(start, end)
  if (selected.length === 0) {
    const insert = marker + marker
    const out = value.slice(0, start) + insert + value.slice(end)
    const cursor = start + marker.length
    return { value: out, selectionStart: cursor, selectionEnd: cursor }
  }

  const before = value.slice(Math.max(0, start - marker.length), start)
  const after = value.slice(end, end + marker.length)
  if (before === marker && after === marker) {
    const out = value.slice(0, start - marker.length) + selected + value.slice(end + marker.length)
    return {
      value: out,
      selectionStart: start - marker.length,
      selectionEnd: end - marker.length,
    }
  }

  if (
    selected.length >= marker.length * 2 &&
    selected.startsWith(marker) &&
    selected.endsWith(marker)
  ) {
    const inner = selected.slice(marker.length, selected.length - marker.length)
    const out = value.slice(0, start) + inner + value.slice(end)
    return { value: out, selectionStart: start, selectionEnd: start + inner.length }
  }

  const out = value.slice(0, start) + marker + selected + marker + value.slice(end)
  return {
    value: out,
    selectionStart: start + marker.length,
    selectionEnd: end + marker.length,
  }
}

function insertLink(value: string, start: number, end: number, linkText: string): TextEditResult {
  const selected = value.slice(start, end)
  const text = selected || linkText
  const url = 'https://'
  const markup = `[${text}](${url})`
  const out = value.slice(0, start) + markup + value.slice(end)
  if (selected.length > 0) {
    const urlStart = start + 1 + text.length + 2
    return { value: out, selectionStart: urlStart, selectionEnd: urlStart + url.length }
  }
  const textStart = start + 1
  return { value: out, selectionStart: textStart, selectionEnd: textStart + text.length }
}

function insertCodeBlock(value: string, start: number, end: number): TextEditResult {
  const selected = value.slice(start, end)
  const before = value.slice(0, start)
  const after = value.slice(end)
  const leading = before.length > 0 && !before.endsWith('\n') ? '\n' : ''
  const trailing = after.length > 0 && !after.startsWith('\n') ? '\n' : ''
  const fence = '```'
  if (selected.length > 0) {
    const block = `${leading}${fence}\n${selected}\n${fence}${trailing}`
    const out = before + block + after
    const innerStart = start + leading.length + fence.length + 1
    return {
      value: out,
      selectionStart: innerStart,
      selectionEnd: innerStart + selected.length,
    }
  }
  const block = `${leading}${fence}\n\n${fence}${trailing}`
  const out = before + block + after
  const cursor = start + leading.length + fence.length + 1
  return { value: out, selectionStart: cursor, selectionEnd: cursor }
}

function insertRule(value: string, start: number, end: number): TextEditResult {
  const before = value.slice(0, start)
  const after = value.slice(end)
  const leading =
    before.length === 0 ? '' : before.endsWith('\n\n') ? '' : before.endsWith('\n') ? '\n' : '\n\n'
  const block = `${leading}---\n\n`
  const out = before + block + after
  const position = before.length + block.length
  return { value: out, selectionStart: position, selectionEnd: position }
}

function insertTable(
  value: string,
  start: number,
  end: number,
  header: [string, string],
): TextEditResult {
  const [first, second] = header
  const before = value.slice(0, start)
  const after = value.slice(end)
  const leading =
    before.length === 0 ? '' : before.endsWith('\n\n') ? '' : before.endsWith('\n') ? '\n' : '\n\n'
  const trailing = after.length === 0 || after.startsWith('\n') ? '' : '\n'
  const block = `| ${first} | ${second} |\n| --- | --- |\n|  |  |\n|  |  |`
  const out = before + leading + block + trailing + after
  const headerStart = before.length + leading.length + 2
  return { value: out, selectionStart: headerStart, selectionEnd: headerStart + first.length }
}

function transformHeading(lines: string[]): string[] {
  const nonEmpty = lines.filter((line) => line.length > 0)
  if (nonEmpty.length > 0 && nonEmpty.every((line) => HEADING_RE.test(line))) {
    return lines.map((line) => (line.length > 0 ? line.replace(HEADING_RE, '') : line))
  }
  return lines.map((line) => {
    if (line.length === 0) return lines.length === 1 ? '## ' : line
    return `## ${line.replace(HEADING_RE, '')}`
  })
}

function transformQuote(lines: string[]): string[] {
  const nonEmpty = lines.filter((line) => line.length > 0)
  if (nonEmpty.length > 0 && nonEmpty.every((line) => QUOTE_RE.test(line))) {
    return lines.map((line) => (line.length > 0 ? line.replace(QUOTE_RE, '') : line))
  }
  return lines.map((line) => {
    if (line.length === 0) return lines.length === 1 ? '> ' : line
    return QUOTE_RE.test(line) ? line : `> ${line}`
  })
}

function transformUnordered(lines: string[]): string[] {
  const nonEmpty = lines.filter((line) => line.length > 0)
  if (nonEmpty.length > 0 && nonEmpty.every((line) => UL_RE.test(line))) {
    return lines.map((line) => (line.length > 0 ? line.replace(UL_RE, '') : line))
  }
  return lines.map((line) => {
    if (line.length === 0) return lines.length === 1 ? '- ' : line
    return UL_RE.test(line) ? line : `- ${line}`
  })
}

function transformOrdered(lines: string[]): string[] {
  const nonEmpty = lines.filter((line) => line.length > 0)
  if (nonEmpty.length > 0 && nonEmpty.every((line) => OL_RE.test(line))) {
    return lines.map((line) => (line.length > 0 ? line.replace(OL_RE, '') : line))
  }
  let counter = 0
  return lines.map((line) => {
    if (line.length === 0) return lines.length === 1 ? '1. ' : line
    if (OL_RE.test(line)) return line
    counter += 1
    return `${counter}. ${line}`
  })
}

function transformTask(lines: string[]): string[] {
  const nonEmpty = lines.filter((line) => line.length > 0)
  if (nonEmpty.length > 0 && nonEmpty.every((line) => TASK_RE.test(line))) {
    return lines.map((line) => (line.length > 0 ? line.replace(TASK_RE, '') : line))
  }
  return lines.map((line) => {
    if (line.length === 0) return lines.length === 1 ? '- [ ] ' : line
    if (TASK_RE.test(line)) return line
    const body = UL_RE.test(line) ? line.replace(UL_RE, '') : line
    return `- [ ] ${body}`
  })
}

export function applyMarkdownAction(
  action: FormatAction,
  value: string,
  selectionStart: number,
  selectionEnd: number,
  options: MarkdownActionOptions = {},
): TextEditResult {
  const start = clamp(value, Math.min(selectionStart, selectionEnd))
  const end = clamp(value, Math.max(selectionStart, selectionEnd))

  switch (action) {
    case 'bold':
      return wrapInline(value, start, end, '**')
    case 'italic':
      return wrapInline(value, start, end, '*')
    case 'inlineCode':
      return wrapInline(value, start, end, '`')
    case 'heading':
      return transformLines(value, start, end, transformHeading)
    case 'quote':
      return transformLines(value, start, end, transformQuote)
    case 'ul':
      return transformLines(value, start, end, transformUnordered)
    case 'ol':
      return transformLines(value, start, end, transformOrdered)
    case 'task':
      return transformLines(value, start, end, transformTask)
    case 'link':
      return insertLink(value, start, end, options.linkText ?? 'link text')
    case 'codeBlock':
      return insertCodeBlock(value, start, end)
    case 'rule':
      return insertRule(value, start, end)
    case 'table':
      return insertTable(value, start, end, options.tableHeader ?? ['Column 1', 'Column 2'])
  }
}

export function insertImageMarkdown(
  value: string,
  start: number,
  end: number,
  alt: string,
  url: string,
): TextEditResult {
  const from = clamp(value, Math.min(start, end))
  const to = clamp(value, Math.max(start, end))
  const cleanUrl = url.replace(/[\r\n]+/g, '').trim()
  const cleanAlt = alt
    .replace(/[\r\n]+/g, ' ')
    .replace(/[\\[\]]/g, '\\$&')
    .trim()
  const markup = `![${cleanAlt}](${cleanUrl})`
  const out = value.slice(0, from) + markup + value.slice(to)
  const position = from + markup.length
  return { value: out, selectionStart: position, selectionEnd: position }
}
