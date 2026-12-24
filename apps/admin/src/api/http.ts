export interface ApiErrorInit {
  status: number
  code: string
  message: string
  requestId?: string | null
}

export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly requestId: string | null

  constructor(init: ApiErrorInit) {
    super(init.message)
    this.name = 'ApiError'
    this.status = init.status
    this.code = init.code
    this.requestId = init.requestId ?? null
  }
}

export interface ApiRequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'DELETE'
  body?: unknown
  token?: string
  /**
   * 携带令牌的请求收到 401 时是否触发全局未授权处理，默认触发。
   * 登录校验、退出登录等由调用方自行决定后续跳转的场景可关闭。
   */
  notifyUnauthorized?: boolean
}

type UnauthorizedHandler = (token: string) => void

let unauthorizedHandler: UnauthorizedHandler | null = null

export function setUnauthorizedHandler(handler: UnauthorizedHandler | null): void {
  unauthorizedHandler = handler
}

const REQUEST_TIMEOUT_MS = 15_000

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

async function readPayload(response: Response): Promise<unknown> {
  const text = await response.text()
  if (!text) return undefined
  try {
    return JSON.parse(text) as unknown
  } catch {
    return undefined
  }
}

function buildHttpError(status: number, payload: unknown, response: Response): ApiError {
  const data = isRecord(payload) ? payload : {}
  const code = typeof data.code === 'string' && data.code ? data.code : `HTTP_${status}`
  const message = typeof data.message === 'string' && data.message ? data.message : `HTTP ${status}`
  const headerRequestId = response.headers.get('X-Request-Id')
  const bodyRequestId = typeof data.requestId === 'string' && data.requestId ? data.requestId : null

  return new ApiError({
    status,
    code,
    message,
    requestId: bodyRequestId ?? (headerRequestId || null),
  })
}

export async function apiRequest<T>(path: string, options: ApiRequestOptions = {}): Promise<T> {
  const { method = 'GET', body, token, notifyUnauthorized = true } = options
  const controller = new AbortController()
  const timeoutId = window.setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS)

  const headers: Record<string, string> = { Accept: 'application/json' }
  const multipart = body instanceof FormData
  if (body !== undefined && !multipart) headers['Content-Type'] = 'application/json'
  if (token) headers.Authorization = `Bearer ${token}`

  try {
    let response: Response
    try {
      response = await fetch(path, {
        method,
        headers,
        body: multipart ? body : JSON.stringify(body),
        credentials: 'omit',
        cache: 'no-store',
        signal: controller.signal,
      })
    } catch (error) {
      const timedOut = controller.signal.aborted
      throw new ApiError({
        status: 0,
        code: timedOut ? 'TIMEOUT' : 'NETWORK_ERROR',
        message:
          timedOut
            ? 'Request timed out'
            : error instanceof Error && error.message
              ? error.message
              : 'Network error',
      })
    }

    if (response.ok && method !== 'GET' && path.startsWith('/api/v1/admin/') &&
        !/^\/api\/v1\/admin\/(auth|media)(\/|\?|$)/.test(path) &&
        !(path.startsWith('/api/v1/admin/articles') && (method === 'DELETE' ||
          (isRecord(body) && body.status !== 'PUBLISHED')))) {
      window.dispatchEvent(new Event('public-content-saved'))
    }
    if (response.status === 204) return undefined as T

    const payload = await readPayload(response).catch(() => undefined)

    if (!response.ok) {
      const apiError = buildHttpError(response.status, payload, response)
      if (response.status === 401 && token && notifyUnauthorized) {
        unauthorizedHandler?.(token)
      }
      throw apiError
    }

    return payload as T
  } finally {
    window.clearTimeout(timeoutId)
  }
}
