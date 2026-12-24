import { createPinia } from 'pinia';
import { createApp } from 'vue';
import { createRouter, createWebHistory } from 'vue-router';
async function start() {
  const url = new URL(location.href);
  const legacy = url.pathname.replace(/\/$/, '');
  const tabs: Record<string, string> = { '/moments':'timeline', '/music':'music', '/albums':'album', '/games':'games' };
  if (legacy in tabs) {
    url.pathname = '/d/life';
    url.searchParams.set('tab', tabs[legacy]!);
  } else if (['/articles','/notes','/projects','/about'].includes(legacy)) {
    url.pathname = '/d' + legacy;
  } else if (/^\/articles\/[a-z0-9-]+$/.test(legacy)) {
    url.pathname = '/d/articles';
    url.searchParams.set('post', legacy.slice('/articles/'.length));
  }
  if (!/^\/d(?:\/(?:articles|notes|life|projects|about|community))?\/?$/.test(url.pathname)) {
    url.pathname = '/d';
    url.search = '';
  }
  url.searchParams.delete('mode');
  if (url.searchParams.get('scene') === 'classic') url.searchParams.delete('scene');
  history.replaceState(history.state, '', url);
  const [{ default: Studio }] = await Promise.all([
    import('./Studio.vue'),
    import('./site').then(module=>module.loadSite()),
  ]);
  await import('./studio.css');
  const router = createRouter({
    history: createWebHistory(),
    routes: [{ path: '/:pathMatch(.*)*', component: Studio }],
    scrollBehavior: (to, from, saved) => saved ??
      (to.path === '/d/articles' && to.path === from.path && to.query.scene !== 'classic' && !to.query.post && !from.query.post ? false : { top: 0 }),
  });
  router.beforeEach(to => {
    if ('mode' in to.query || to.query.scene === 'classic') {
      const query = { ...to.query };
      delete query.mode;
      if (query.scene === 'classic') delete query.scene;
      return { path: to.path, query, hash: to.hash };
    }
  });
  const app = createApp(Studio).use(createPinia()).use(router);
  await router.isReady();
  app.mount('#app');
}
if (import.meta.env.DEV || import.meta.env.MODE === 'static-preview') {
  void start().catch(error=>{
    console.error('站点加载失败', error);
    document.getElementById('boot-retry')?.removeAttribute('hidden');
  });
}
