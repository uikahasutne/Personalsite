<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import type { FormInstance, FormRules } from 'element-plus'
import { Hide, InfoFilled, Lock, User, View } from '@element-plus/icons-vue'

import BrandMark from '@/components/common/BrandMark.vue'
import ErrorNotice from '@/components/common/ErrorNotice.vue'
import ThemeMenu from '@/components/common/ThemeMenu.vue'
import { useI18n, type MessageKey } from '@/i18n'
import { isLoginReason, resolveSafeRedirect, type LoginReason } from '@/router/session'
import { useAuthStore, type SessionLockReason } from '@/stores/auth'
import { isRetryableError } from '@/utils/errors'

interface LoginForm {
  username: string
  password: string
}

const props = defineProps<{ lockReason?: SessionLockReason }>()

const NOTICE_META: Record<LoginReason, { key: MessageKey; type: 'warning' | 'success' }> = {
  required: { key: 'login.notices.required', type: 'warning' },
  expired: { key: 'login.notices.expired', type: 'warning' },
  loggedOut: { key: 'login.notices.loggedOut', type: 'success' },
}

const { t } = useI18n()
const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

const formRef = ref<FormInstance>()
const form = reactive<LoginForm>({ username: '', password: '' })
const submitting = ref(false)
const loginError = ref<unknown>(null)
const passwordVisible = ref(false)
const noticeDismissed = ref(false)
const mainId = computed(() => props.lockReason ? 'locked-login-main' : 'main-content')

const rules = computed<FormRules<LoginForm>>(() => ({
  username: [
    {
      required: true,
      whitespace: true,
      message: t('login.username.required'),
      trigger: ['blur', 'change'],
    },
    { max: 64, message: t('login.username.max'), trigger: ['blur', 'change'] },
  ],
  password: [
    {
      required: true,
      message: t('login.password.required'),
      trigger: ['blur', 'change'],
    },
  ],
}))

const loginNotice = computed(() => {
  if (props.lockReason) {
    const key = props.lockReason === 'idle' ? 'login.notices.idleLocked' : 'login.notices.expiredLocked'
    return { key, type: 'warning' } as const
  }
  const reason = route.query.reason
  if (!isLoginReason(reason) || reason === 'required') return null
  const meta = NOTICE_META[reason]
  return { reason, key: meta.key, type: meta.type }
})

const showNotice = computed(() => (props.lockReason || !noticeDismissed.value) && loginNotice.value !== null)

watch(
  () => route.query.reason,
  () => {
    noticeDismissed.value = false
  },
)

function togglePasswordVisibility(): void {
  passwordVisible.value = !passwordVisible.value
}

async function handleSubmit(): Promise<void> {
  if (submitting.value) return
  noticeDismissed.value = true
  loginError.value = null

  const valid = formRef.value ? await formRef.value.validate().catch(() => false) : false
  if (!valid) return

  submitting.value = true
  const unlocking = Boolean(props.lockReason)
  try {
    await auth.login(form.username, form.password)
    form.password = ''
    if (unlocking) return
    const target = resolveSafeRedirect(route.query.redirect)
    await router.replace(target)
  } catch (error) {
    loginError.value = error
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  void nextTick(() => {
    const input = document.getElementById('login-username')
    if (input instanceof HTMLInputElement) input.focus()
  })
})
</script>

<template>
  <div class="login-page">
    <a class="skip-link" :href="`#${mainId}`">{{ t('common.skipToMain') }}</a>
    <header class="login-header">
      <div class="brand" role="group" :aria-label="t('app.name')">
        <BrandMark :size="34" />
        <span class="brand__text">
          <span class="brand__site">{{ t('desk.name') }}</span>
          <span class="brand__badge">{{ t('app.shortName') }}</span>
        </span>
      </div>
      <ThemeMenu v-if="!lockReason" />
    </header>

    <main :id="mainId" class="login-main" tabindex="-1">
      <section class="login-card" aria-labelledby="login-title">
        <div class="login-intro">
          <h1 id="login-title" class="login-title">{{ t('login.title') }}</h1>
          <p class="login-subtitle">{{ t('login.subtitle') }}</p>
        </div>

        <el-alert
          v-if="showNotice && loginNotice"
          :type="loginNotice.type"
          :closable="false"
          show-icon
          :title="t(loginNotice.key)"
          :role="loginNotice.type === 'success' ? 'status' : 'alert'"
        />

        <ErrorNotice
          v-if="loginError"
          :error="loginError"
          context="login"
          :title="t('login.errorTitle')"
          :show-retry="isRetryableError(loginError)"
          :retrying="submitting"
          :retry-label="t('login.retry')"
          @retry="handleSubmit"
        />

        <el-form
          ref="formRef"
          class="login-form"
          :model="form"
          :rules="rules"
          label-position="top"
          size="large"
          :disabled="submitting"
          :aria-busy="submitting"
          @submit.prevent="handleSubmit"
        >
          <el-form-item :label="t('login.username.label')" prop="username">
            <el-input
              id="login-username"
              v-model="form.username"
              name="username"
              autocomplete="username"
              autocapitalize="none"
              spellcheck="false"
              :prefix-icon="User"
              :placeholder="t('login.username.placeholder')"
              maxlength="64"
              aria-required="true"
            />
          </el-form-item>

          <el-form-item :label="t('login.password.label')" prop="password">
            <el-input
              id="login-password"
              v-model="form.password"
              name="password"
              :type="passwordVisible ? 'text' : 'password'"
              autocomplete="current-password"
              :prefix-icon="Lock"
              :placeholder="t('login.password.placeholder')"
              aria-required="true"
            >
              <template #suffix>
                <button
                  type="button"
                  class="password-toggle"
                  :aria-label="
                    passwordVisible ? t('login.password.hide') : t('login.password.show')
                  "
                  :title="passwordVisible ? t('login.password.hide') : t('login.password.show')"
                  :disabled="submitting"
                  @click="togglePasswordVisibility"
                >
                  <el-icon :size="18" aria-hidden="true">
                    <component :is="passwordVisible ? Hide : View" />
                  </el-icon>
                </button>
              </template>
            </el-input>
          </el-form-item>

          <el-button
            type="primary"
            size="large"
            native-type="submit"
            class="login-submit"
            :loading="submitting"
            :disabled="submitting"
          >
            {{ submitting ? t('login.submitting') : t('login.submit') }}
          </el-button>
        </el-form>

        <p class="login-hint">
          <el-icon :size="16" aria-hidden="true">
            <InfoFilled />
          </el-icon>
          <span>{{ t('login.memoryHint') }}</span>
        </p>
      </section>
    </main>
  </div>
</template>

<style scoped>
.login-page {
  display: flex;
  flex-direction: column;
  min-height: 100dvh;
  padding: 0 clamp(24px, 6vw, 96px);
  background: var(--glass);
}
.login-page::before {
  content: '';
  position: fixed;
  inset: 0 46% 0 0;
  background: url('../../../web/studio/desk.png') 54% center / cover;
}
@media (min-width: 850px) {
  .login-page {
    margin-left: 54%;
  }
  .login-card {
    max-width: 360px;
  }
}
@media (max-width: 849px) {
  .login-page::before {
    position: static;
    height: 24vh;
    margin-inline: calc(-1 * clamp(24px, 6vw, 96px));
    background-position: center 54%;
  }
}

.login-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
  width: 100%;
  max-width: 72rem;
  margin: 0 auto;
  padding: 1.25rem 0;
}

.brand {
  display: inline-flex;
  align-items: center;
  gap: 0.625rem;
  color: var(--ink);
}

.brand__text {
  display: flex;
  flex-direction: column;
  line-height: 1.25;
}

.brand__site {
  font-family: var(--title);
  font-size: 1rem;
  font-weight: 600;
  letter-spacing: 0.02em;
}

.brand__badge {
  color: var(--muted);
  font-size: 0.875rem;
}

.login-main {
  display: flex;
  flex: 1;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 1.25rem;
  width: 100%;
  padding: 1.5rem 0 2.5rem;
}

.login-main:focus {
  outline: none;
}

.login-card {
  display: flex;
  flex-direction: column;
  gap: 1.5rem;
  width: min(100%, 27rem);

  box-sizing: border-box;
}

.login-intro {
  display: flex;
  flex-direction: column;
  gap: 0.5rem;
}

.login-title {
  font-size: clamp(1.625rem, 4vw, 2rem);
  letter-spacing: 0.01em;
}

.login-subtitle {
  color: var(--muted);
  font-size: 0.9375rem;
  line-height: 1.65;
}

.login-form {
  display: flex;
  flex-direction: column;
}

.login-form :deep(.el-form-item) {
  margin-bottom: 1.25rem;
}

.login-form :deep(.el-form-item__error) {
  padding-top: 0.375rem;
  line-height: 1.5;
}

.login-submit {
  width: 100%;
  min-height: 2.875rem;
  margin-top: 0.25rem;
  border-radius: 0.875rem;
  font-size: 1rem;
}

.password-toggle {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 2.5rem;
  height: 2.5rem;
  margin-right: -0.5rem;
  border: none;
  border-radius: 0.5rem;
  background: transparent;
  color: var(--muted);
  cursor: pointer;
  transition:
    color var(--duration) ease,
    background-color var(--duration) ease;
}

.password-toggle:hover:not(:disabled) {
  background-color: color-mix(in srgb, var(--accent) 10%, transparent);
  color: var(--accent);
}

.password-toggle:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: 1px;
}

.password-toggle:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}

.login-hint {
  display: flex;
  align-items: flex-start;
  gap: 0.5rem;
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.65;
}

.login-hint .el-icon {
  flex: none;
  margin-top: 0.2rem;
  color: var(--accent);
}
</style>
