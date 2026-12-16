import type { MessageKey } from '@/i18n';
import {
  DEFAULT_MODULES,
  DEFAULT_NAVIGATION,
  type BackgroundKey,
  type ModuleKey,
  type NavKey,
  type SiteSettings,
} from './settings';

export type NavRouteName =
  | 'home'
  | 'articles'
  | 'categories'
  | 'tags'
  | 'archives'
  | 'moments'
  | 'music'
  | 'games'
  | 'albums'
  | 'projects'
  | 'about';

export interface NavItem {
  key: NavKey;
  routeName: NavRouteName;
  labelKey: MessageKey;
}

export type ImplementedModule = 'latest' | 'categories' | 'archives' | 'moments' | 'collections';

const navLabelKeys: Record<NavKey, MessageKey> = {
  home: 'nav.home',
  articles: 'nav.articles',
  categories: 'nav.categories',
  tags: 'nav.tags',
  archives: 'nav.archives',
  moments: 'nav.moments',
  music: 'nav.music',
  games: 'nav.games',
  albums: 'nav.albums',
  projects: 'nav.projects',
  about: 'nav.about',
  links: 'nav.links',
  guestbook: 'nav.guestbook',
};

// Routes with a real page. Reserved settings values without a page yet
// (links, guestbook) stay in the store but are not rendered as links.
const implementedRoutes: Partial<Record<NavKey, NavRouteName>> = {
  home: 'home',
  articles: 'articles',
  categories: 'categories',
  tags: 'tags',
  archives: 'archives',
  moments: 'moments',
  music: 'music',
  games: 'games',
  albums: 'albums',
  projects: 'projects',
  about: 'about',
};

const implementedModuleSet = new Set<ModuleKey>([
  'latest',
  'categories',
  'archives',
  'moments',
  'collections',
]);

const defaultNavItems: readonly NavItem[] = DEFAULT_NAVIGATION.flatMap((key) => {
  const routeName = implementedRoutes[key];
  return routeName ? [{ key, routeName, labelKey: navLabelKeys[key] }] : [];
});

export const navItems: readonly NavItem[] = defaultNavItems;

export function resolveVisibleNav(settings: SiteSettings | null): NavItem[] {
  if (!settings) return [...defaultNavItems];
  const items: NavItem[] = [];
  for (const key of settings.navigation) {
    const routeName = implementedRoutes[key];
    if (!routeName) continue;
    items.push({ key, routeName, labelKey: navLabelKeys[key] });
  }
  return items.length > 0 ? items : [...defaultNavItems];
}

export function resolveVisibleModules(settings: SiteSettings | null): ImplementedModule[] {
  const modules = settings ? settings.modules : DEFAULT_MODULES;
  return modules.filter((module): module is ImplementedModule => implementedModuleSet.has(module));
}

export function isNavActive(currentRouteName: unknown, target: NavRouteName): boolean {
  if (target === 'articles') {
    return currentRouteName === 'articles' || currentRouteName === 'article-detail';
  }
  return currentRouteName === target;
}

export function backgroundKeyForRoute(routeName: unknown): BackgroundKey | null {
  switch (routeName) {
    case 'home':
      return 'home';
    case 'articles':
      return 'articles';
    case 'article-detail':
      return 'articleDetail';
    case 'categories':
      return 'categories';
    case 'tags':
      return 'tags';
    case 'archives':
      return 'archives';
    case 'moments':
      return 'moments';
    case 'music':
      return 'music';
    case 'games':
      return 'games';
    case 'albums':
      return 'albums';
    case 'projects':
      return 'projects';
    case 'about':
      return 'about';
    default:
      return null;
  }
}
