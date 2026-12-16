import type { MessageKey } from './zh-CN';

const en: Record<MessageKey, string> = {
  'meta.title': 'Personal Blog',
  'meta.titleHome': 'Personal Blog · Site Entry',
  'meta.titleNotFound': 'Page Not Found · Personal Blog',
  'meta.description': 'Personal blog entry: theme and motion preferences with live service status.',

  'a11y.skipToContent': 'Skip to main content',
  'a11y.brandHome': 'Personal Blog, back to home',

  'brand.name': 'Personal Blog',
  'brand.note': 'Site entry',

  'controls.theme.legend': 'Theme',
  'controls.theme.light': 'Light',
  'controls.theme.dark': 'Dark',
  'controls.theme.system': 'System',
  'controls.motion.label': 'Motion',
  'controls.motion.hint': 'Follows system by default, can be toggled at any time',

  'hero.eyebrow': 'Site entry · In progress',
  'hero.title': 'Write slowly. Live attentively.',
  'hero.lead':
    'Technical notes, personal projects, and the small moments of life will live here: music, games, a photo album, and words worth saying. The visitor site is being built; theme preferences and live service status are available first.',
  'hero.primaryCta': 'View service status',
  'hero.secondaryCta': 'See the current stage',
  'hero.preferenceHint':
    'Theme and motion can be adjusted in the header at any time; choices stay in this browser.',

  'status.eyebrow': 'Health probe',
  'status.heading': 'Service status',
  'status.description':
    'Reads /api/v1/health directly to show the real probe result of the service and database; retry immediately when a request fails.',
  'status.endpointLabel': 'Endpoint',
  'status.endpoint': 'GET /api/v1/health',
  'status.tagChecking': 'Checking',
  'status.tagUp': 'Healthy',
  'status.tagDown': 'Unavailable',
  'status.tagError': 'Error',
  'status.checkingTitle': 'Checking service status…',
  'status.checkingDescription': 'Requesting the backend health endpoint.',
  'status.upTitle': 'Service is running',
  'status.upDescription': 'The health check returned 200 with status UP.',
  'status.downTitle': 'Service is temporarily unavailable',
  'status.downDescription':
    'The health check returned 503; the backend cannot serve requests right now.',
  'status.errorTitle': 'Unable to get service status',
  'status.errorTimeout': 'The request timed out. Make sure the local backend is running.',
  'status.errorNetwork':
    'Could not reach the service. Make sure the local backend is running and /api is proxied.',
  'status.errorUnexpected': 'The service response does not match the health check contract.',
  'status.errorHttp': 'The service returned an unexpected HTTP status ({status}).',
  'status.retry': 'Retry',
  'status.refresh': 'Check again',
  'status.retryHint':
    'You can retry later; if the problem persists, share the error code and request ID with the administrator.',
  'status.detail.checkedAt': 'Checked at',
  'status.detail.latency': 'Latency',
  'status.detail.httpStatus': 'HTTP status',
  'status.detail.serviceStatus': 'Service status',
  'status.detail.errorCode': 'Error code',
  'status.detail.requestId': 'Request ID',
  'status.detail.message': 'Message',
  'status.latencyValue': '{ms} ms',

  'current.eyebrow': 'Current stage',
  'current.heading': 'What works today',
  'current.description':
    'Only real, available features are shown; sections that are not open yet have no clickable entry.',
  'current.openTitle': 'Available',
  'current.openBadge': 'Live',
  'current.featureThemeTitle': 'Theme preference',
  'current.featureThemeDescription':
    'Light, dark, or follow system; the choice is saved in this browser.',
  'current.featureMotionTitle': 'Motion preference',
  'current.featureMotionDescription':
    'Turn motion on or off at any time; until then it follows the system reduced-motion setting.',
  'current.featureHealthTitle': 'Service status',
  'current.featureHealthDescription':
    'Reads the real health endpoint and shows the reason with a retry action on failure.',
  'current.upcomingTitle': 'Planned sections',
  'current.upcomingBadge': 'Coming soon',
  'current.upcomingDescription':
    'Articles, categories and tags, archive, moments, music, games, gallery, projects, friend links, and guestbook will open in later stages.',
  'current.upcomingNote': 'No entries are offered before they open, so there are no empty pages or dead links.',
  'current.upcomingArticles': 'Articles',
  'current.upcomingTaxonomy': 'Categories & tags',
  'current.upcomingArchive': 'Archive',
  'current.upcomingMoments': 'Moments',
  'current.upcomingMusic': 'Music',
  'current.upcomingGames': 'Games',
  'current.upcomingGallery': 'Gallery',
  'current.upcomingProjects': 'Projects',
  'current.upcomingLinks': 'Friend links',
  'current.upcomingGuestbook': 'Guestbook',

  'footer.note': 'Local development · only real, working features are shown',
  'footer.rights': '© {year} Personal Blog',
  'footer.preferences': 'Theme and motion preferences stay in this browser only.',

  'notFound.eyebrow': '404',
  'notFound.title': 'This page has not been written yet',
  'notFound.description': 'The address does not exist, or the page is not open yet.',
  'notFound.backHome': 'Back to home',
  'notFound.viewStatus': 'View service status',
};

export default en;
