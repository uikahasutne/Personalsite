export const HEALTH_ENDPOINT = '/api/v1/health';
export const HEALTH_TIMEOUT_MS = 8000;

export type HealthErrorReason = 'timeout' | 'network' | 'unexpected' | 'http';

export interface HealthUp {
  outcome: 'up';
  httpStatus: 200;
  status: 'UP';
  latencyMs: number;
  checkedAt: number;
  requestId: string | null;
}

export interface HealthDown {
  outcome: 'down';
  httpStatus: 503;
  code: string;
  message: string | null;
  latencyMs: number;
  checkedAt: number;
  requestId: string | null;
}

export interface HealthError {
  outcome: 'error';
  reason: HealthErrorReason;
  httpStatus: number | null;
  code: string | null;
  message: string | null;
  latencyMs: number | null;
  checkedAt: number;
  requestId: string | null;
}

export type HealthResult = HealthUp | HealthDown | HealthError;

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function pickString(value: unknown): string | null {
  return typeof value === 'string' && value.length > 0 ? value : null;
}

async function readJson(response: Response): Promise<unknown> {
  const text = await response.text();
  if (!text) return null;
  try {
    return JSON.parse(text) as unknown;
  } catch {
    return null;
  }
}

function elapsedSince(startedAt: number): number {
  return Math.max(0, Math.round(performance.now() - startedAt));
}

export async function checkHealth(): Promise<HealthResult> {
  const startedAt = performance.now();
  const controller = new AbortController();
  let timedOut = false;
  const timer = window.setTimeout(() => {
    timedOut = true;
    controller.abort();
  }, HEALTH_TIMEOUT_MS);

  try {
    const response = await fetch(HEALTH_ENDPOINT, {
      method: 'GET',
      headers: { Accept: 'application/json' },
      cache: 'no-store',
      credentials: 'omit',
      signal: controller.signal,
    });
    const latencyMs = elapsedSince(startedAt);
    const headerRequestId = pickString(response.headers.get('X-Request-Id'));
    const body = await readJson(response);
    const record = isRecord(body) ? body : null;
    const requestId = pickString(record?.['requestId']) ?? headerRequestId;
    const code = pickString(record?.['code']);
    const message = pickString(record?.['message']);
    const checkedAt = Date.now();

    if (response.status === 200 && record?.['status'] === 'UP') {
      return { outcome: 'up', httpStatus: 200, status: 'UP', latencyMs, checkedAt, requestId };
    }

    if (response.status === 503) {
      return {
        outcome: 'down',
        httpStatus: 503,
        code: code ?? 'SERVICE_UNAVAILABLE',
        message,
        latencyMs,
        checkedAt,
        requestId,
      };
    }

    if (response.status === 200) {
      return {
        outcome: 'error',
        reason: 'unexpected',
        httpStatus: 200,
        code: code ?? 'INVALID_RESPONSE',
        message,
        latencyMs,
        checkedAt,
        requestId,
      };
    }

    return {
      outcome: 'error',
      reason: 'http',
      httpStatus: response.status,
      code: code ?? `HTTP_${response.status}`,
      message,
      latencyMs,
      checkedAt,
      requestId,
    };
  } catch (error) {
    const aborted = timedOut || (error instanceof DOMException && error.name === 'AbortError');
    return {
      outcome: 'error',
      reason: aborted ? 'timeout' : 'network',
      httpStatus: null,
      code: null,
      message: null,
      latencyMs: null,
      checkedAt: Date.now(),
      requestId: null,
    };
  } finally {
    window.clearTimeout(timer);
  }
}
