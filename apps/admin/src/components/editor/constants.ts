import type { FormatAction } from './markdownActions'

export const MAX_MARKDOWN_CHARS = 500_000
export const MAX_IMAGE_BYTES = 8 * 1024 * 1024
export const IMAGE_MAX_DIMENSION = 8192
export const IMAGE_MAX_PIXELS = 20_000_000

export const TOOLBAR_ACTIONS: readonly FormatAction[] = [
  'bold',
  'italic',
  'heading',
  'quote',
  'inlineCode',
  'codeBlock',
  'link',
  'ul',
  'ol',
  'task',
  'rule',
  'table',
]

export type AutosaveState = 'idle' | 'waiting' | 'saving' | 'saved' | 'error'
