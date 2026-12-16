import { createRouter, createWebHistory } from 'vue-router';
import type { MessageKey } from '@/i18n';
import { setDetailTitle } from '@/lib/page-meta';
import HomeView from '@/views/HomeView.vue';
import NotFoundView from '@/views/NotFoundView.vue';

declare module 'vue-router' {
  interface RouteMeta {
    titleKey?: MessageKey;
    quiet?: boolean;
  }
}

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    {
      path: '/',
      name: 'home',
      component: HomeView,
      meta: { titleKey: 'meta.titleHome' },
    },
    {
      path: '/articles',
      name: 'articles',
      component: () => import('@/views/ArticlesView.vue'),
      meta: { titleKey: 'meta.titleArticles' },
    },
    {
      path: '/articles/:slug',
      name: 'article-detail',
      component: () => import('@/views/ArticleDetailView.vue'),
      meta: { titleKey: 'meta.titleArticle', quiet: true },
    },
    {
      path: '/categories',
      name: 'categories',
      component: () => import('@/views/CategoriesView.vue'),
      meta: { titleKey: 'meta.titleCategories' },
    },
    {
      path: '/tags',
      name: 'tags',
      component: () => import('@/views/TagsView.vue'),
      meta: { titleKey: 'meta.titleTags' },
    },
    {
      path: '/archives',
      name: 'archives',
      component: () => import('@/views/ArchivesView.vue'),
      meta: { titleKey: 'meta.titleArchives' },
    },
    {
      path: '/moments',
      name: 'moments',
      component: () => import('@/views/MomentsView.vue'),
      meta: { titleKey: 'meta.titleMoments' },
    },
    {
      path: '/music',
      name: 'music',
      // Owned by T08P; the view and global player are mounted here and in App.vue.
      component: () => import('@/views/MusicView.vue'),
      meta: { titleKey: 'meta.titleMusic' },
    },
    {
      path: '/games',
      name: 'games',
      component: () => import('@/views/GamesView.vue'),
      meta: { titleKey: 'meta.titleGames' },
    },
    {
      path: '/albums',
      name: 'albums',
      component: () => import('@/views/AlbumsView.vue'),
      meta: { titleKey: 'meta.titleAlbums' },
    },
    {
      path: '/projects',
      name: 'projects',
      component: () => import('@/views/ProjectsView.vue'),
      meta: { titleKey: 'meta.titleProjects' },
    },
    {
      path: '/about',
      name: 'about',
      component: () => import('@/views/AboutView.vue'),
      meta: { titleKey: 'meta.titleAbout' },
    },
    {
      path: '/:pathMatch(.*)*',
      name: 'not-found',
      component: NotFoundView,
      meta: { titleKey: 'meta.titleNotFound' },
    },
  ],
  scrollBehavior(to, _from, savedPosition) {
    if (savedPosition) return savedPosition;
    if (to.hash) return { el: to.hash };
    return { top: 0 };
  },
});

router.afterEach((to) => {
  if (to.name !== 'article-detail') {
    setDetailTitle(null);
  }
});

export default router;
