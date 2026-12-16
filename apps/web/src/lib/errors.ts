import { ApiError } from '@/api/http';
import type { Translator } from '@/i18n';

export function describeApiError(error: unknown, t: Translator): string {
  if (error instanceof ApiError) {
    switch (error.reason) {
      case 'timeout':
        return t('errors.timeout');
      case 'network':
        return t('errors.network');
      case 'unexpected':
        return t('errors.unexpected');
      case 'http':
        if (error.status === 404) return t('errors.notFound');
        if (error.status !== null && error.status >= 500) return t('errors.server');
        return t('errors.http', { status: error.status ?? '?' });
      case 'aborted':
        return t('errors.aborted');
    }
  }
  return t('errors.generic');
}
