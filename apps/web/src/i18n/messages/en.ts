import type { MessageKey } from './zh-CN';

const en: Record<MessageKey, string> = {
  'meta.title': 'Personal Blog',
  'meta.titleHome': 'Personal Blog · Write slowly, live attentively',
  'meta.titleNotFound': 'Page Not Found · Personal Blog',

  'a11y.skipToContent': 'Skip to main content',
  'a11y.brandHome': 'Personal Blog, back to home',

  'brand.name': 'Personal Blog',

  'controls.theme.legend': 'Theme',
  'controls.theme.light': 'Light',
  'controls.theme.dark': 'Dark',
  'controls.theme.system': 'System',
  'controls.motion.label': 'Motion',
  'controls.motion.hint': 'Follows system by default, can be toggled at any time',

  'hero.title': 'Write slowly. Live attentively.',
  'hero.lead':
    'Technical notes and personal projects will gather here, along with music, games, a photo album, and the small moments of everyday life. Drop by whenever you like.',

  'status.heading': 'Site status',
  'status.checkingTitle': 'Checking site status…',
  'status.checkingDescription': 'Checking whether the page and content services are available.',
  'status.upTitle': 'Site is running normally',
  'status.upDescription': 'Pages and content services are available.',
  'status.downTitle': 'Site is temporarily unavailable',
  'status.downDescription': 'The service is recovering. Please try again later.',
  'status.errorTitle': 'Unable to confirm site status',
  'status.errorTimeout': 'The request timed out. Please try again later.',
  'status.errorNetwork': 'Cannot reach the site service right now. Please try again later.',
  'status.errorUnexpected': 'The site returned an unrecognized response. Please try again later.',
  'status.errorHttp': 'The site service is temporarily unavailable (HTTP {status}). Please try again later.',
  'status.retry': 'Retry',
  'status.refresh': 'Check again',
  'status.retryHint': 'If retries keep failing, open Technical details for the error information.',
  'status.details.title': 'Technical details',
  'status.details.endpoint': 'Endpoint',
  'status.details.endpointValue': 'GET /api/v1/health',
  'status.details.checkedAt': 'Checked at',
  'status.details.latency': 'Latency',
  'status.details.httpStatus': 'HTTP status',
  'status.details.serviceStatus': 'Service status',
  'status.details.errorCode': 'Error code',
  'status.details.requestId': 'Request ID',
  'status.details.message': 'Message',
  'status.latencyValue': '{ms} ms',

  'footer.rights': '© {year} Personal Blog',

  'notFound.eyebrow': '404',
  'notFound.title': 'This page has not been written yet',
  'notFound.description': 'The address does not exist, or it has moved.',
  'notFound.backHome': 'Back to home',
  'notFound.viewStatus': 'View site status',
};

export default en;
