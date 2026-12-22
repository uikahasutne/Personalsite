import { apiRequest } from './http'

export const folders = ['COVER','ARTICLE','NOTE','MOMENT','OTHER'] as const
export type Folder = typeof folders[number]
export interface Media {
  folder: Folder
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

export function listMedia(params: { page: number; size: number; q?: string; folder?: Folder | '' }, token: string) {
  const query = new URLSearchParams({ page: String(params.page), size: String(params.size) })
  if (params.folder) query.set('folder', params.folder)
  if (params.q?.trim()) query.set('q', params.q.trim())
  return apiRequest<MediaPage>(`${endpoint}?${query}`, { token })
}

export function uploadMedia(file: File, token: string, folder: Folder = 'OTHER') {
  const body = new FormData()
  body.append('file', file)
  return apiRequest<Media>(endpoint + '?folder=' + folder, { method: 'POST', body, token })
}

export function moveMedia(id: string, folder: Folder, token: string) {
  return apiRequest<void>(endpoint + '/' + encodeURIComponent(id) + '/folder?folder=' + folder, { method: 'PUT', token })
}

export function deleteMedia(id: string, token: string) {
  return apiRequest<void>(`${endpoint}/${encodeURIComponent(id)}`, { method: 'DELETE', token })
}
