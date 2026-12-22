import { apiGet, buildQueryString, type RequestOptions } from './http';
import {
  optionalText,
  parseBase,
  parsePage,
  recordValue,
  stringArrayValue,
  stringValue,
  type Page,
  type PageParams,
  type ResourceBase,
} from './records';

// Public content modules from docs/FEATURES.md. List responses are paginated
// {items,page,size,total}; modules without content return an empty page.

export type GamePlayStatus = 'WISHLIST' | 'PLAYING' | 'COMPLETED' | 'PAUSED' | 'DROPPED';
export type ProjectStatus = 'PLANNED' | 'ACTIVE' | 'COMPLETED' | 'ARCHIVED';

export const GAME_STATUSES: readonly GamePlayStatus[] = [
  'WISHLIST',
  'PLAYING',
  'COMPLETED',
  'PAUSED',
  'DROPPED',
];

export const PROJECT_STATUSES: readonly ProjectStatus[] = [
  'PLANNED',
  'ACTIVE',
  'COMPLETED',
  'ARCHIVED',
];

const GAME_STATUS_SET = new Set<string>(GAME_STATUSES);
const PROJECT_STATUS_SET = new Set<string>(PROJECT_STATUSES);

// ---------- Moments ----------

export interface Moment extends ResourceBase {
  channel: 'timeline' | 'screen' | 'trips';
  text: string;
  images: string[];
  publishedAt: string | null;
}

export const MOMENT_MAX_IMAGES = 12;

function parseMoment(value: unknown): Moment {
  const record = recordValue(value);
  return {
    ...parseBase(record),
    channel: record['channel']==='trips'||record['channel']==='screen' ? record['channel'] : 'timeline',
    text: optionalText(record['text']),
    images: stringArrayValue(record['images']),
    publishedAt: typeof record['publishedAt'] === 'string' ? record['publishedAt'] : null,
  };
}

export function listMoments(
  params: PageParams & {channel?: Moment['channel']} = {},
  options: RequestOptions = {},
): Promise<Page<Moment>> {
  const query = buildQueryString({ page: params.page ?? 1, size: params.size ?? 10, channel: params.channel });
  return apiGet(`/moments${query}`, (value) => parsePage(value, parseMoment), options);
}

// ---------- Games ----------

export interface Game extends ResourceBase {
  title: string;
  cover: string;
  description: string;
  playStatus: GamePlayStatus;
  rating: number | null;
  hours: number | null;
  review: string;
  steamAppId: string | null;
}

function parseGame(value: unknown): Game {
  const record = recordValue(value);
  const status = stringValue(record['playStatus']);
  const ratingValue = record['rating'];
  const hoursValue = record['hours'];
  return {
    ...parseBase(record),
    title: stringValue(record['title']),
    cover: optionalText(record['cover']),
    description: optionalText(record['description']),
    playStatus: GAME_STATUS_SET.has(status) ? (status as GamePlayStatus) : 'WISHLIST',
    rating:
      typeof ratingValue === 'number' && Number.isFinite(ratingValue) ? ratingValue : null,
    hours: typeof hoursValue === 'number' && Number.isFinite(hoursValue) ? hoursValue : null,
    review: optionalText(record['review']),
    steamAppId:
      typeof record['steamAppId'] === 'string' && record['steamAppId'].length > 0
        ? record['steamAppId']
        : null,
  };
}

export function listGames(
  params: PageParams = {},
  options: RequestOptions = {},
): Promise<Page<Game>> {
  const query = buildQueryString({ page: params.page ?? 1, size: params.size ?? 12 });
  return apiGet(`/games${query}`, (value) => parsePage(value, parseGame), options);
}

// ---------- Albums & photos ----------

export interface Album extends ResourceBase {
  title: string;
  description: string;
  cover: string;
}

export interface Photo extends ResourceBase {
  albumId: string;
  image: string;
  caption: string;
  width: number | null;
  height: number | null;
}

function parseAlbum(value: unknown): Album {
  const record = recordValue(value);
  return {
    ...parseBase(record),
    title: stringValue(record['title']),
    description: optionalText(record['description']),
    cover: optionalText(record['cover']),
  };
}

function parsePhoto(value: unknown): Photo {
  const record = recordValue(value);
  const width = record['width'];
  const height = record['height'];
  return {
    ...parseBase(record),
    albumId: stringValue(record['albumId']),
    image: stringValue(record['image']),
    caption: optionalText(record['caption']),
    width: typeof width === 'number' && Number.isFinite(width) && width > 0 ? width : null,
    height: typeof height === 'number' && Number.isFinite(height) && height > 0 ? height : null,
  };
}

export function listAlbums(
  params: PageParams = {},
  options: RequestOptions = {},
): Promise<Page<Album>> {
  const query = buildQueryString({ page: params.page ?? 1, size: params.size ?? 24 });
  return apiGet(`/albums${query}`, (value) => parsePage(value, parseAlbum), options);
}

export interface PhotoParams extends PageParams {
  albumId: string;
}

export function listPhotos(
  params: PhotoParams,
  options: RequestOptions = {},
): Promise<Page<Photo>> {
  const query = buildQueryString({
    page: params.page ?? 1,
    size: params.size ?? 24,
    albumId: params.albumId,
  });
  return apiGet(`/photos${query}`, (value) => parsePage(value, parsePhoto), options);
}

// ---------- Projects ----------

export interface Project extends ResourceBase {
  title: string;
  cover: string;
  description: string;
  techStack: string[];
  repoUrl: string;
  demoUrl: string;
  status: ProjectStatus;
}

function parseProject(value: unknown): Project {
  const record = recordValue(value);
  const status = stringValue(record['status']);
  return {
    ...parseBase(record),
    title: stringValue(record['title']),
    cover: optionalText(record['cover']),
    description: optionalText(record['description']),
    techStack: stringArrayValue(record['techStack']),
    repoUrl: optionalText(record['repoUrl']),
    demoUrl: optionalText(record['demoUrl']),
    status: PROJECT_STATUS_SET.has(status) ? (status as ProjectStatus) : 'PLANNED',
  };
}

export function listProjects(
  params: PageParams = {},
  options: RequestOptions = {},
): Promise<Page<Project>> {
  const query = buildQueryString({ page: params.page ?? 1, size: params.size ?? 12 });
  return apiGet(`/projects${query}`, (value) => parsePage(value, parseProject), options);
}

// Public detail endpoint used to resolve album deep links that point at an
// album beyond the loaded list pages (404 RESOURCE_NOT_FOUND when missing or
// unpublished).
export function getAlbum(id: string, options: RequestOptions = {}): Promise<Album> {
  return apiGet(`/albums/${encodeURIComponent(id)}`, parseAlbum, options);
}
