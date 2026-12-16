import { apiRequest } from './http'

export interface Media {
  id: string
  originalName: string
  mimeType: 'image/png' | 'image/jpeg'
  sizeBytes: number
  width: number
  height: number
  url: string
  createdAt: string
}

export interface MediaPage {
  items: Media[]
  page: number
  size: number
  total: number
}

const endpoint = '/api/v1/admin/media'

export function listMedia(params: { page: number; size: number; q?: string }, token: string) {
  const query = new URLSearchParams({ page: String(params.page), size: String(params.size) })
  if (params.q?.trim()) query.set('q', params.q.trim())
  return apiRequest<MediaPage>(`${endpoint}?${query}`, { token })
}

export function uploadMedia(file: File, token: string) {
  const body = new FormData()
  body.append('file', file)
  return apiRequest<Media>(endpoint, { method: 'POST', body, token })
}

export function deleteMedia(id: string, token: string) {
  return apiRequest<void>(`${endpoint}/${encodeURIComponent(id)}`, { method: 'DELETE', token })
}
