import { createApp } from 'vue';
import Studio from './Studio.vue';
import './studio.css';
if (import.meta.env.DEV) createApp(Studio).mount('#app');
