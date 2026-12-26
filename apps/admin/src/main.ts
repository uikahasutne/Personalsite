import { createApp } from 'vue'
import { createPinia } from 'pinia'
import {
  ElAlert,
  ElButton,
  ElCard,
  ElConfigProvider,
  ElDropdown,
  ElDropdownItem,
  ElDropdownMenu,
  ElForm,
  ElFormItem,
  ElIcon,
  ElInput,
  ElOption,
  ElRadio,
  ElSelect,
  ElTag,
} from 'element-plus'

import '@blog/theme/tokens.css'
import 'element-plus/dist/index.css'
import 'element-plus/theme-chalk/dark/css-vars.css'
import './styles/main.css'

import App from './App.vue'
import router from './router'
import { installMediaPreview } from './privateMedia'
import { setUnauthorizedHandler } from './api/http'
import { useAuthStore } from './stores/auth'
import { useThemeStore } from './stores/theme'

const app = createApp(App)
const pinia = createPinia()

app.use(pinia)

useThemeStore(pinia).init()

for (const plugin of [
  ElAlert,
  ElButton,
  ElCard,
  ElConfigProvider,
  ElDropdown,
  ElDropdownItem,
  ElDropdownMenu,
  ElForm,
  ElFormItem,
  ElIcon,
  ElInput,
  ElOption,
  ElRadio,
  ElSelect,
  ElTag,
]) {
  app.use(plugin)
}

app.use(router)

const auth = useAuthStore(pinia)
installMediaPreview(auth)
setUnauthorizedHandler((token) => {
  if (token === auth.token) auth.lockSession('expired')
})

for (const eventName of ['keydown', 'pointerdown', 'input', 'wheel']) {
  window.addEventListener(eventName, auth.recordActivity, { capture: true, passive: true })
}
window.addEventListener('focus', auth.checkDeadline)
window.addEventListener('pageshow', auth.checkDeadline)
document.addEventListener('visibilitychange', auth.checkDeadline)

router
  .isReady()
  .then(() => {
    app.mount('#app')
  })
  .catch((error: unknown) => {
    console.error('Failed to start admin application', error)
  })
