import type { TaxonomyMessages } from './zh-CN'

export const enUS: TaxonomyMessages = {
  'taxonomy.eyebrow': 'Content',
  'taxonomy.title': 'Categories & Tags',
  'taxonomy.subtitle':
    'Manage article categories and tags, see how many articles (including drafts) reference each term, and create, rename or delete unreferenced terms.',
  'taxonomy.tabs.label': 'Switch between categories and tags',
  'taxonomy.kind.categories': 'Categories',
  'taxonomy.kind.tags': 'Tags',
  'taxonomy.kindWord.categories': 'category',
  'taxonomy.kindWord.tags': 'tag',

  'taxonomy.create.title': 'New {kind}',
  'taxonomy.create.label': '{kind} name',
  'taxonomy.create.placeholder': 'Enter a {kind} name (1–40 characters)',
  'taxonomy.create.hint':
    'After trimming, the name must be 1–40 characters. A duplicate {kind} name is reported as a conflict.',
  'taxonomy.create.submit': 'Create {kind}',
  'taxonomy.create.submitting': 'Creating…',
  'taxonomy.create.success': 'Created {kind} “{name}”.',

  'taxonomy.validation.empty': 'Enter a {kind} name.',
  'taxonomy.validation.tooLong':
    'The {kind} name cannot exceed 40 characters (currently {count}).',

  'taxonomy.search.label': 'Search {kind}',
  'taxonomy.search.inputLabel': 'Search {kind} by name',
  'taxonomy.search.placeholder': 'Enter a name keyword (up to 100 characters)',
  'taxonomy.search.submit': 'Search',
  'taxonomy.search.reset': 'Reset',

  'taxonomy.list.label': '{kind} list',
  'taxonomy.list.summary': '{total} {kind} terms in total',
  'taxonomy.list.refreshing': 'Refreshing the list…',
  'taxonomy.list.loading': 'Loading {kind} list…',
  'taxonomy.list.error.title': 'Unable to load the {kind} list',
  'taxonomy.list.error.description':
    'The {kind} list could not be loaded from the server. Check the network or backend service and retry.',
  'taxonomy.list.empty.title': 'No {kind} yet',
  'taxonomy.list.empty.description':
    'Create a {kind} above, or type a name while editing an article to create one automatically.',
  'taxonomy.list.emptyFiltered.title': 'No matching {kind}',
  'taxonomy.list.emptyFiltered.description':
    'No {kind} matches the current keyword. Adjust the keyword or clear the filter.',
  'taxonomy.list.emptyFiltered.action': 'Clear filters',
  'taxonomy.list.outOfRange.title': 'No {kind} on this page',
  'taxonomy.list.outOfRange.description':
    'The requested page is beyond the current results. Go back to the first page to continue.',
  'taxonomy.list.outOfRange.action': 'Back to first page',
  'taxonomy.list.count': 'Referenced articles',
  'taxonomy.list.countValue': '{count} (incl. drafts)',
  'taxonomy.list.countNone': '0 (incl. drafts)',

  'taxonomy.item.rename': 'Rename',
  'taxonomy.item.renameAria': 'Rename {kind}: {name}',
  'taxonomy.item.delete': 'Delete',
  'taxonomy.item.deleteAria': 'Delete {kind}: {name}',

  'taxonomy.rename.label': 'Edit {kind} name',
  'taxonomy.rename.save': 'Save',
  'taxonomy.rename.saving': 'Saving…',
  'taxonomy.rename.cancel': 'Cancel',
  'taxonomy.rename.success': 'Renamed {kind} “{oldName}” to “{newName}”.',

  'taxonomy.delete.title': 'Delete {kind}',
  'taxonomy.delete.message': 'Delete {kind} “{name}”? This cannot be undone.',
  'taxonomy.delete.hint':
    'Deleting a term never deletes or changes any article; a {kind} still referenced by articles (including drafts) cannot be deleted.',
  'taxonomy.delete.confirm': 'Delete',
  'taxonomy.delete.deleting': 'Deleting…',
  'taxonomy.delete.cancel': 'Cancel',
  'taxonomy.delete.success': 'Deleted {kind} “{name}”.',
  'taxonomy.delete.objectLabel': '{kind} to delete',
  'taxonomy.delete.objectCount': 'Referenced articles: {count} (incl. drafts)',

  'taxonomy.error.conflict': 'A {kind} with this name already exists. Change the name and try again.',
  'taxonomy.error.inUse':
    '“{name}” is still referenced by {count} articles (including drafts) and cannot be deleted. Remove it or switch to another {kind} in those articles first.',
  'taxonomy.error.notFound':
    'This {kind} no longer exists. Refresh the list to see the latest data.',
  'taxonomy.error.validation':
    'The submitted name is invalid: after trimming it must be 1–40 characters.',
  'taxonomy.error.network': 'Cannot reach the server. Check your connection and try again.',
  'taxonomy.error.timeout': 'The request timed out. Please try again.',
  'taxonomy.error.server': 'The server failed while processing the request. Please try again later.',
  'taxonomy.error.unauthorized': 'Your session has expired. Please sign in again.',
  'taxonomy.error.unknown': 'The operation failed. Please try again.',
  'taxonomy.error.retry': 'Retry',
  'taxonomy.error.close': 'Close',

  'taxonomy.pagination.label': '{kind} list pagination',
  'taxonomy.pagination.previous': 'Previous',
  'taxonomy.pagination.next': 'Next',
  'taxonomy.pagination.pageInfo': 'Page {page} of {pages}',

  'articleDelete.action': 'Delete',
  'articleDelete.actionAria': 'Delete draft: {title}',
  'articleDelete.publishedHint':
    'Published articles must be withdrawn to a draft before they can be deleted.',
  'articleDelete.confirmTitle': 'Delete draft',
  'articleDelete.confirmMessage': 'Delete the draft “{title}”? This cannot be undone.',
  'articleDelete.confirmHint':
    'Only the article itself is deleted; media, categories or tags it references are kept.',
  'articleDelete.confirm': 'Delete',
  'articleDelete.deleting': 'Deleting…',
  'articleDelete.cancel': 'Cancel',
  'articleDelete.success': 'Deleted draft “{title}”.',
  'articleDelete.objectTitle': 'Title',
  'articleDelete.objectSlug': 'Slug',
  'articleDelete.objectStatus': 'Status',
  'articleDelete.error.title': 'Delete failed',
  'articleDelete.error.published':
    'The article is published and cannot be deleted directly. Withdraw it to a draft in the editor first.',
  'articleDelete.error.notFound':
    'The article does not exist or was already deleted. Refresh the list to see the latest data.',
  'articleDelete.error.other':
    'An error occurred while deleting the draft. The draft is kept; please try again.',
}
