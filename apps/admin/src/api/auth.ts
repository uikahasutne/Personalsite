import { ApiError, apiRequest } from './http'

export interface LoginPayload {
  username: string
  password: string
}

export interface LoginResponse {
  accessToken: string
  expiresAt: string
  username: string
}

export type AdminRole = 'ADMIN'

export interface MeResponse {
  username: string
  role: AdminRole
}

export interface AuthRequestOptions {
  notifyUnauthorized?: boolean
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function invalidResponse(): ApiError {
  return new ApiError({
    status: 0,
    code: 'INVALID_RESPONSE',
    message: 'Unexpected response payload',
  })
}

export async function login(payload: LoginPayload): Promise<LoginResponse> {
  const data = await apiRequest<unknown>('/api/v1/admin/auth/login', {
    method: 'POST',
    body: payload,
  })

  if (
    !isRecord(data) ||
    typeof data.accessToken !== 'string' ||
    data.accessToken.length === 0 ||
    typeof data.expiresAt !== 'string' ||
    data.expiresAt.length === 0 ||
    typeof data.username !== 'string' ||
    data.username.length === 0
  ) {
    throw invalidResponse()
  }

  return {
    accessToken: data.accessToken,
    expiresAt: data.expiresAt,
    username: data.username,
  }
}

export async function fetchMe(
  token: string,
  options: AuthRequestOptions = {},
): Promise<MeResponse> {
  const data = await apiRequest<unknown>('/api/v1/admin/auth/me', {
    token,
    notifyUnauthorized: options.notifyUnauthorized,
  })

  if (
    !isRecord(data) ||
    typeof data.username !== 'string' ||
    data.username.length === 0 ||
    data.role !== 'ADMIN'
  ) {
    throw invalidResponse()
  }

  return { username: data.username, role: 'ADMIN' }
}

export async function logout(token: string, options: AuthRequestOptions = {}): Promise<void> {
  await apiRequest<unknown>('/api/v1/admin/auth/logout', {
    method: 'POST',
    token,
    notifyUnauthorized: options.notifyUnauthorized,
  })
}
