import { createRouter, createWebHistory } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'

import { ApiError } from '@/api/http'
import { translate, type MessageKey } from '@/i18n'
import type { FeatureCollection } from '@/api/features'
import { useAuthStore } from '@/stores/auth'
import { loginLocation, resolveSafeRedirect } from './session'

declare module 'vue-router' {
  interface RouteMeta {
    requiresAuth?: boolean
    guestOnly?: boolean
    titleKey?: MessageKey
    featureKind?: FeatureCollection
  }
}

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/LoginView.vue'),
    meta: { guestOnly: true, titleKey: 'meta.login' },
  },
  {
    path: '/',
    component: () => import('@/layouts/AdminLayout.vue'),
    meta: { requiresAuth: true },
    children: [
      { path: '', redirect: { name: 'dashboard' } },
      {
        path: 'dashboard',
        name: 'dashboard',
        component: () => import('@/views/DashboardView.vue'),
        meta: { titleKey: 'meta.dashboard' },
      },
      {
        path: 'articles',
        name: 'articles',
        component: () => import('@/views/ArticleListView.vue'),
        meta: { titleKey: 'meta.articles' },
      },
      {
        path: 'articles/new',
        name: 'article-new',
        component: () => import('@/views/ArticleEditView.vue'),
        meta: { titleKey: 'meta.articleNew' },
      },
      {
        path: 'articles/:id/edit',
        name: 'article-edit',
        component: () => import('@/views/ArticleEditView.vue'),
        meta: { titleKey: 'meta.articleEdit' },
      },
      {
        path: 'moments',
        name: 'moments',
        component: () => import('@/views/features/FeatureListView.vue'),
        meta: { titleKey: 'meta.moments', featureKind: 'moments' },
      },
      {
        path: 'moments/new',
        name: 'moments-new',
        component: () => import('@/views/features/FeatureEditView.vue'),
        meta: { titleKey: 'meta.moments', featureKind: 'moments' },
      },
      {
        path: 'moments/:id/edit',
        name: 'moments-edit',
        component: () => import('@/views/features/FeatureEditView.vue'),
        meta: { titleKey: 'meta.moments', featureKind: 'moments' },
      },
      {
        path: 'music',
        name: 'music',
        component: () => import('@/views/features/FeatureListView.vue'),
        meta: { titleKey: 'meta.music', featureKind: 'music' },
      },
      {
        path: 'music/new',
        name: 'music-new',
        component: () => import('@/views/features/FeatureEditView.vue'),
        meta: { titleKey: 'meta.music', featureKind: 'music' },
      },
      {
        path: 'music/:id/edit',
        name: 'music-edit',
        component: () => import('@/views/features/FeatureEditView.vue'),
        meta: { titleKey: 'meta.music', featureKind: 'music' },
      },
      {
        path: 'games',
        name: 'games',
        component: () => import('@/views/features/FeatureListView.vue'),
        meta: { titleKey: 'meta.games', featureKind: 'games' },
      },
      {
        path: 'games/new',
        name: 'games-new',
        component: () => import('@/views/features/FeatureEditView.vue'),
        meta: { titleKey: 'meta.games', featureKind: 'games' },
      },
      {
        path: 'games/:id/edit',
        name: 'games-edit',
        component: () => import('@/views/features/FeatureEditView.vue'),
        meta: { titleKey: 'meta.games', featureKind: 'games' },
      },
      {
        path: 'albums',
        name: 'albums',
        component: () => import('@/views/features/FeatureListView.vue'),
        meta: { titleKey: 'meta.albums', featureKind: 'albums' },
      },
      {
        path: 'albums/new',
        name: 'albums-new',
        component: () => import('@/views/features/FeatureEditView.vue'),
        meta: { titleKey: 'meta.albums', featureKind: 'albums' },
      },
      {
        path: 'albums/:id/edit',
        name: 'albums-edit',
        component: () => import('@/views/features/FeatureEditView.vue'),
        meta: { titleKey: 'meta.albums', featureKind: 'albums' },
      },
      {
        path: 'photos',
        name: 'photos',
        component: () => import('@/views/features/FeatureListView.vue'),
        meta: { titleKey: 'meta.photos', featureKind: 'photos' },
      },
      {
        path: 'photos/new',
        name: 'photos-new',
        component: () => import('@/views/features/FeatureEditView.vue'),
        meta: { titleKey: 'meta.photos', featureKind: 'photos' },
      },
      {
        path: 'photos/:id/edit',
        name: 'photos-edit',
        component: () => import('@/views/features/FeatureEditView.vue'),
        meta: { titleKey: 'meta.photos', featureKind: 'photos' },
      },
      {
        path: 'projects',
        name: 'projects',
        component: () => import('@/views/features/FeatureListView.vue'),
        meta: { titleKey: 'meta.projects', featureKind: 'projects' },
      },
      {
        path: 'projects/new',
        name: 'projects-new',
        component: () => import('@/views/features/FeatureEditView.vue'),
        meta: { titleKey: 'meta.projects', featureKind: 'projects' },
      },
      {
        path: 'projects/:id/edit',
        name: 'projects-edit',
        component: () => import('@/views/features/FeatureEditView.vue'),
        meta: { titleKey: 'meta.projects', featureKind: 'projects' },
      },
      {
        path: 'profile',
        name: 'profile',
        component: () => import('@/views/features/ProfileView.vue'),
        meta: { titleKey: 'meta.profile' },
      },
      {
        path: 'taxonomy',
        name: 'taxonomy',
        component: () => import('@/views/TaxonomyView.vue'),
        meta: { titleKey: 'meta.taxonomy' },
      },
      {
        path: 'media',
        name: 'media',
        component: () => import('@/views/MediaView.vue'),
        meta: { titleKey: 'meta.media' },
      },
      {
        path: 'settings',
        name: 'settings',
        component: () => import('@/views/SettingsView.vue'),
        meta: { titleKey: 'meta.settings' },
      },
    ],
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'not-found',
    component: () => import('@/views/NotFoundView.vue'),
    meta: { titleKey: 'meta.notFound' },
  },
]

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes,
  scrollBehavior(_to, _from, savedPosition) {
    return savedPosition ?? { top: 0 }
  },
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  const requiresAuth = to.matched.some((record) => record.meta.requiresAuth)

  if (requiresAuth) {
    if (!auth.hasSession) return loginLocation('required', to.fullPath)
    if (auth.isExpired()) {
      auth.clearSession()
      return loginLocation('expired', to.fullPath)
    }
    if (!auth.verified) {
      try {
        await auth.loadMe({ notifyUnauthorized: false })
      } catch (error) {
        if (error instanceof ApiError && error.status === 401) {
          return loginLocation('expired', to.fullPath)
        }
        // 会话仍在但校验失败：允许进入工作台并展示带重试的错误状态
      }
    }
    return true
  }

  if (to.meta.guestOnly) {
    if (auth.hasSession && !auth.isExpired()) {
      if (auth.verified) return resolveSafeRedirect(to.query.redirect)
      try {
        await auth.loadMe({ notifyUnauthorized: false })
        return resolveSafeRedirect(to.query.redirect)
      } catch {
        auth.clearSession()
        return true
      }
    }
    if (auth.hasSession && auth.isExpired()) auth.clearSession()
    return true
  }

  return true
})

router.afterEach((to) => {
  const pageTitle = to.meta.titleKey ? translate(to.meta.titleKey) : null
  document.title = pageTitle ? `${pageTitle} · ${translate('app.name')}` : translate('app.name')
})

export default router
