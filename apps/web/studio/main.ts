import { createPinia } from 'pinia';
import { createApp } from 'vue';
import Studio from './Studio.vue';
import './studio.css';
import { createRouter, createWebHistory } from 'vue-router';
if (import.meta.env.DEV) {
  const router = createRouter({
    history: createWebHistory(),
    routes: [{ path: '/:pathMatch(.*)*', component: Studio }],
    scrollBehavior: (to, from, saved) => saved ??
      (to.path === '/d/articles' && to.path === from.path && to.query.scene !== 'classic' && !to.query.post && !from.query.post ? false : { top: 0 }),
  });
  const app = createApp(Studio).use(createPinia()).use(router);
  void router.isReady().then(() => app.mount('#app'));
}
