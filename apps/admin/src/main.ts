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
import { loginLocation } from './router/session'
import { setUnauthorizedHandler } from './api/http'
import { setSessionExpiredHandler, useAuthStore } from './stores/auth'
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

setUnauthorizedHandler(() => {
  const auth = useAuthStore(pinia)
  auth.clearSession()
  const current = router.currentRoute.value
  if (current.name === 'login') return
  void router.replace(loginLocation('expired', current.fullPath))
})

setSessionExpiredHandler(() => {
  const current = router.currentRoute.value
  if (current.name === 'login') return
  void router.replace(loginLocation('expired', current.fullPath))
})

router
  .isReady()
  .then(() => {
    app.mount('#app')
  })
  .catch((error: unknown) => {
    console.error('Failed to start admin application', error)
  })
