<script setup lang="ts">
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import { ElMessage, ElMessageBox } from 'element-plus'
import { defineAsyncComponent, watch } from 'vue'
import { RouterView } from 'vue-router'

import { useAuthStore } from '@/stores/auth'

const LoginView = defineAsyncComponent(() => import('@/views/LoginView.vue'))
const auth = useAuthStore()

watch(() => auth.lockReason, (reason) => {
  if (!reason) return
  ElMessageBox.close()
  ElMessage.closeAll()
})
</script>

<template>
  <el-config-provider :locale="zhCn">
    <div v-show="!auth.lockReason" :inert="!!auth.lockReason">
      <RouterView />
    </div>
    <div v-if="auth.lockReason" id="admin-session-lock">
      <LoginView :lock-reason="auth.lockReason" />
    </div>
  </el-config-provider>
</template>

<style>
/* Editor dialogs and menus teleported to the body must also be hidden during reauthentication. */
body:has(#admin-session-lock) > :is(.el-overlay, [id^='el-popper-container-']) {
  display: none !important;
}
</style>
