import { createPinia } from 'pinia';
import { createApp } from 'vue';
import { createRouter, createWebHistory } from 'vue-router';
async function start() {
  if (import.meta.env.MODE === 'static-preview' && !/^\/d(?:\/|$)/.test(location.pathname)) {
    history.replaceState(null, '', '/d' + location.search + location.hash);
  }
  if (import.meta.env.DEV && location.pathname.replace(/\/$/, '') === '/workbench') {
    const { default: Workbench } = await import('./Workbench.vue');
    createApp(Workbench).mount('#app');
    return;
  }
  const { default: Studio } = await import('./Studio.vue');
  await import('./studio.css');
  const router = createRouter({
    history: createWebHistory(),
    routes: [{ path: '/:pathMatch(.*)*', component: Studio }],
    scrollBehavior: (to, from, saved) => saved ??
      (to.path === '/d/articles' && to.path === from.path && to.query.scene !== 'classic' && !to.query.post && !from.query.post ? false : { top: 0 }),
  });
  const app = createApp(Studio).use(createPinia()).use(router);
  void router.isReady().then(() => app.mount('#app'));
}
if (import.meta.env.DEV || import.meta.env.MODE === 'static-preview') void start();
