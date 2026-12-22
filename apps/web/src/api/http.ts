export const API_BASE = '/api/v1';
export const DEFAULT_TIMEOUT_MS = 10000;

export type ApiErrorReason = 'aborted' | 'timeout' | 'network' | 'http' | 'unexpected';

export interface ApiErrorInit {
  reason: ApiErrorReason;
  code: string;
  message?: string | null;
  status?: number | null;
  requestId?: string | null;
}

export class ApiError extends Error {
  readonly reason: ApiErrorReason;
  readonly code: string;
  readonly status: number | null;
  readonly requestId: string | null;

  constructor(init: ApiErrorInit) {
    super(init.message ?? init.code);
    this.name = 'ApiError';
    this.reason = init.reason;
    this.code = init.code;
    this.status = init.status ?? null;
    this.requestId = init.requestId ?? null;
  }
}

export interface RequestOptions {
  signal?: AbortSignal;
  timeoutMs?: number;
}

export type ResponseParser<T> = (data: unknown) => T;

export type QueryValue = string | number | null | undefined;

export function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

export function pickString(value: unknown): string | null {
  return typeof value === 'string' && value.length > 0 ? value : null;
}

export function invalidResponse(): ApiError {
  return new ApiError({
    reason: 'unexpected',
    code: 'INVALID_RESPONSE',
    message: 'The content service returned an unexpected response.',
  });
}

export function isAbortError(error: unknown): boolean {
  return error instanceof ApiError && error.reason === 'aborted';
}

export function buildQueryString(params: Record<string, QueryValue>): string {
  const search = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value === null || value === undefined || value === '') continue;
    search.set(key, String(value));
  }
  const serialized = search.toString();
  return serialized ? `?${serialized}` : '';
}

function parseJsonBody(text: string): { ok: true; value: unknown } | { ok: false } {
  if (!text) return { ok: true, value: null };
  try {
    return { ok: true, value: JSON.parse(text) as unknown };
  } catch {
    return { ok: false };
  }
}

async function request<T>(
  method: 'GET' | 'POST',
  path: string,
  parse: ResponseParser<T>,
  options: RequestOptions = {},
): Promise<T> {
  const { signal, timeoutMs = DEFAULT_TIMEOUT_MS } = options;
  if (signal?.aborted) {
    throw new ApiError({ reason: 'aborted', code: 'ABORTED', message: 'Request aborted' });
  }

  const controller = new AbortController();
  let timedOut = false;
  const onExternalAbort = (): void => controller.abort();
  signal?.addEventListener('abort', onExternalAbort, { once: true });
  const timer = window.setTimeout(() => {
    timedOut = true;
    controller.abort();
  }, timeoutMs);

  try {
    const response = await fetch(`${API_BASE}${path}`, {
      method,
      headers: { Accept: 'application/json' },
      cache: 'no-store',
      credentials: 'omit',
      signal: controller.signal,
    });
    const text = await response.text();
    const body = parseJsonBody(text);

    if (!response.ok) {
      const record = body.ok && isRecord(body.value) ? body.value : null;
      throw new ApiError({
        reason: 'http',
        status: response.status,
        code: pickString(record?.['code']) ?? `HTTP_${response.status}`,
        message: pickString(record?.['message']),
        requestId:
          pickString(record?.['requestId']) ?? pickString(response.headers.get('X-Request-Id')),
      });
    }

    if (!body.ok) throw invalidResponse();

    try {
      return parse(body.value);
    } catch (error) {
      if (error instanceof ApiError) throw error;
      throw invalidResponse();
    }
  } catch (error) {
    if (error instanceof ApiError) throw error;
    if (signal?.aborted && !timedOut) {
      throw new ApiError({ reason: 'aborted', code: 'ABORTED', message: 'Request aborted' });
    }
    if (timedOut) {
      throw new ApiError({ reason: 'timeout', code: 'TIMEOUT', message: 'Request timed out' });
    }
    if (error instanceof DOMException && error.name === 'AbortError') {
      throw new ApiError({ reason: 'aborted', code: 'ABORTED', message: 'Request aborted' });
    }
    throw new ApiError({
      reason: 'network',
      code: 'NETWORK_ERROR',
      message: error instanceof Error ? error.message : null,
    });
  } finally {
    window.clearTimeout(timer);
    signal?.removeEventListener('abort', onExternalAbort);
  }
}

export function apiGet<T>(
  path: string,
  parse: ResponseParser<T>,
  options: RequestOptions = {},
): Promise<T> {
  if (import.meta.env.MODE === 'static-preview' && /^\/(projects|games|albums|photos|music|moments)\?/.test(path)) {
    return readSnapshot(path, parse, options);
  }
  return request('GET', path, parse, options);
}

export function apiPost<T>(
  path: string,
  parse: ResponseParser<T>,
  options: RequestOptions = {},
): Promise<T> {
  return request('POST', path, parse, options);
}

const snapshots = new Map<string, unknown[]>();

// Static builds store public collections once, independent of each view's page size.
async function readSnapshot<T>(path: string, parse: ResponseParser<T>, options: RequestOptions): Promise<T> {
  const url = new URL(path, window.location.origin);
  const page = Number(url.searchParams.get('page') || 1);
  const size = Number(url.searchParams.get('size') || 20);
  let rows = snapshots.get(url.pathname);
  if (!rows) {
    const response = await fetch(url.pathname + '.json', { signal: options.signal });
    if (!response.ok) throw invalidResponse();
    const data: unknown = await response.json();
    if (!Array.isArray(data)) throw invalidResponse();
    rows = data;
    snapshots.set(url.pathname, rows);
  }
  const album = url.searchParams.get('albumId');
  const channel = url.searchParams.get('channel');
  const items = album ? rows.filter(row => isRecord(row) && row['albumId'] === album)
    : channel ? rows.filter(row => isRecord(row) && (row['channel'] ?? 'timeline') === channel) : rows;
  return parse({ page, size, total: items.length, items: items.slice((page - 1) * size, page * size) });
}
