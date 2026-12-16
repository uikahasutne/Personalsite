import '@blog/theme/tokens.css';
import './styles/main.css';
import { createPinia } from 'pinia';
import { createApp } from 'vue';
import App from './App.vue';
import { vReveal } from './directives/reveal';
import router from './router';
import { usePreferencesStore } from './stores/preferences';

const app = createApp(App);
const pinia = createPinia();

app.use(pinia);
usePreferencesStore(pinia).init();
app.directive('reveal', vReveal);
app.use(router);
app.mount('#app');
