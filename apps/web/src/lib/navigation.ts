import type { MessageKey } from '@/i18n';

export type NavRouteName = 'home' | 'articles' | 'categories' | 'tags' | 'archives';

export interface NavItem {
  routeName: NavRouteName;
  labelKey: MessageKey;
}

export const navItems: readonly NavItem[] = [
  { routeName: 'home', labelKey: 'nav.home' },
  { routeName: 'articles', labelKey: 'nav.articles' },
  { routeName: 'categories', labelKey: 'nav.categories' },
  { routeName: 'tags', labelKey: 'nav.tags' },
  { routeName: 'archives', labelKey: 'nav.archives' },
];

export function isNavActive(currentRouteName: unknown, target: NavRouteName): boolean {
  if (target === 'articles') {
    return currentRouteName === 'articles' || currentRouteName === 'article-detail';
  }
  return currentRouteName === target;
}
