import { createPinia } from 'pinia';
import { createApp } from 'vue';
import Studio from './Studio.vue';
import './studio.css';
import { createRouter, createWebHistory } from 'vue-router';
if (import.meta.env.DEV) {
  const router = createRouter({
    history: createWebHistory(),
    routes: [{ path: '/:pathMatch(.*)*', component: Studio }],
    scrollBehavior: (_to, _from, saved) => saved ?? { top: 0 },
  });
  const app = createApp(Studio).use(createPinia()).use(router);
  void router.isReady().then(() => app.mount('#app'));
}
