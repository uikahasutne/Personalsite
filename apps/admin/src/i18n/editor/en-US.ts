import type { EditorMessages } from './zh-CN'

export const enUS: EditorMessages = {
  'workbench.label': 'Markdown editor',
  'workbench.modeLabel': 'Switch between edit and preview',
  'workbench.modeEdit': 'Edit',
  'workbench.modePreview': 'Preview',
  'workbench.sourceLabel': 'Markdown source',
  'workbench.previewLabel': 'Live preview',
  'workbench.previewPlaceholder':
    'Type Markdown in the editor to see a safely rendered preview here.',
  'workbench.placeholder': 'Write Markdown here…',
  'workbench.hint':
    'Supports Markdown and toolbar shortcuts. Valid drafts save automatically, and the preview uses the same safe renderer as the public site.',
  'workbench.charCount': '{count} characters',
  'workbench.transferLabel': 'Markdown import and export',
  'workbench.toolbarLabel': 'Markdown formatting toolbar',

  'toolbar.bold': 'Bold',
  'toolbar.italic': 'Italic',
  'toolbar.heading': 'Heading',
  'toolbar.quote': 'Quote',
  'toolbar.inlineCode': 'Inline code',
  'toolbar.codeBlock': 'Code block',
  'toolbar.link': 'Insert link',
  'toolbar.ul': 'Bullet list',
  'toolbar.ol': 'Numbered list',
  'toolbar.task': 'Task list',
  'toolbar.rule': 'Horizontal rule',
  'toolbar.table': 'Insert table',
  'toolbar.uploadImage': 'Upload image',
  'toolbar.linkText': 'link text',
  'toolbar.tableCol1': 'Column 1',
  'toolbar.tableCol2': 'Column 2',

  'transfer.import': 'Import Markdown',
  'transfer.export': 'Export Markdown',
  'transfer.importing': 'Reading Markdown file…',
  'transfer.confirmTitle': 'Replace current body',
  'transfer.confirmMessage':
    'Importing will replace the current body ({count} characters). Continue?',
  'transfer.confirm': 'Replace body',
  'transfer.cancel': 'Cancel',
  'transfer.importSuccess': 'Markdown imported ({count} characters).',
  'transfer.importTooLarge':
    'The selected file exceeds the 500,000-character limit. The existing body was not changed.',
  'transfer.importEncoding':
    'The selected file is not valid UTF-8 text. The existing body was not changed.',
  'transfer.imageFailed': 'Image import failed. Check the local service, Typora or BLOG_IMAGE_ROOTS. Use PNG, JPEG or static WebP up to 8 MB.',
  'transfer.importReadFailed': 'The selected file could not be read. Choose it again and retry.',
  'transfer.importFailedTitle': 'Import failed',
  'transfer.importRetry': 'Choose file again',
  'transfer.exportSuccess': 'Markdown file exported.',
  'transfer.exportFailed': 'Could not export Markdown. Please try again.',
  'transfer.filenameFallback': 'article',

  'autosave.regionLabel': 'Draft autosave status',
  'autosave.pending': 'Changes pending autosave…',
  'autosave.saving': 'Autosaving…',
  'autosave.savedAt': 'Autosaved · {time}',
  'autosave.unsaved': 'Unsaved changes',
  'autosave.pausedInvalid': 'Autosave paused: enter a valid title and slug first.',
  'autosave.disabledPublished':
    'Changes to published articles are not autosaved. Save manually to apply them.',
  'autosave.failedTitle': 'Autosave failed',
  'autosave.failedDescription':
    'Your edits are still kept on this page. Check your connection or try again later.',
  'autosave.retry': 'Retry autosave',

  'meta.newHint':
    'New articles are autosaved as a draft once the title and slug are valid, or you can publish directly.',
  'meta.draftHint':
    'Drafts are visible only in the admin; edits to valid drafts are autosaved.',
  'meta.publishedHint':
    'The article is published and publicly accessible. Changes are not autosaved; withdrawing hides it immediately.',

  'image.dialogTitle': 'Upload and insert image',
  'image.chooseFile': 'Choose image',
  'image.fileHint':
    'PNG or JPEG only, up to 8 MiB, max 8192 px per side and 20 megapixels total.',
  'image.visibilityNotice':
    'Uploaded images become publicly accessible by link immediately. Anyone with the link can view them, so do not upload sensitive content.',
  'image.altLabel': 'Alt text',
  'image.altPlaceholder': 'Briefly describe the image (optional)',
  'image.selectedFile': '{name} · {size}',
  'image.previewAlt': 'Preview of image to upload',
  'image.removeFile': 'Remove selected image',
  'image.upload': 'Upload and insert',
  'image.uploading': 'Uploading…',
  'image.cancel': 'Cancel',
  'image.noFile': 'Choose an image to upload first.',
  'image.invalidType': 'Only PNG or JPEG images are supported.',
  'image.tooLarge': 'The image exceeds the 8 MiB size limit.',
  'image.inserted': 'Image uploaded and inserted into the body.',
  'image.uploadFailedTitle': 'Image upload failed',
  'image.uploadFailedDescription':
    'The selected image is still in the dialog. Review the message and try again.',
  'image.retry': 'Retry upload',
  'image.errors.invalidImage':
    'The image is invalid or exceeds the 8192 px per side / 20 megapixel limit.',
  'image.errors.fileTooLarge': 'The image exceeds the 8 MiB size limit.',
  'image.errors.validation':
    'The upload request is invalid. Make sure exactly one PNG or JPEG image is selected.',
  'image.errors.rateLimited': 'Too many uploads. Please try again later.',
  'image.errors.forbidden': 'This account is not allowed to upload images.',
  'image.errors.unauthorized': 'Your session has expired. Please sign in again.',
  'image.errors.network': 'Cannot reach the server. Check your connection and try again.',
  'image.errors.timeout': 'The upload timed out. Please try again.',
  'image.errors.internal':
    'The server failed while processing the upload. Please try again later.',
  'image.errors.invalidResponse':
    'The server returned an unrecognized upload result. Please try again later.',
  'image.errors.unknown': 'Image upload failed. Please try again.',
}
