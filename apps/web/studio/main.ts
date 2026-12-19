import { createPinia } from 'pinia';
import { createApp } from 'vue';
import Studio from './Studio.vue';
import './studio.css';
if (import.meta.env.DEV) createApp(Studio).use(createPinia()).mount('#app');
