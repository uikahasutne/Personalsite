<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate, useRoute, useRouter } from 'vue-router'
import { ElDialog, ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { ArrowLeft, Loading, View } from '@element-plus/icons-vue'

import {
  createAdminArticle,
  getAdminArticle,
  updateAdminArticle,
  type AdminArticleDetail,
  type ArticleEditInput,
  type ArticleStatus,
} from '@/api/articles'
import { ApiError } from '@/api/http'
import { listAdminTerms } from '@/api/taxonomy'
import type { ContentType } from '@/api/articles'
import ArticleStatusTag from '@/components/articles/ArticleStatusTag.vue'
import ErrorNotice from '@/components/common/ErrorNotice.vue'
import AutosaveStatus from '@/components/editor/AutosaveStatus.vue'
import CoverField from '@/components/editor/CoverField.vue'
import MarkdownPreview from '@/components/editor/MarkdownPreview.vue'
import MarkdownWorkbench from '@/components/editor/MarkdownWorkbench.vue'
import { MAX_MARKDOWN_CHARS, type AutosaveState } from '@/components/editor/constants'
import { useI18n } from '@/i18n'
import { useEditorI18n } from '@/i18n/editor'
import { useAuthStore } from '@/stores/auth'
import { isRetryableError } from '@/utils/errors'
import { publicArticleUrl } from '@/utils/public-site'

type SubmitAction = 'save' | 'publish' | 'withdraw' | 'privatize'
type DraftIssue = 'title' | 'slug' | 'markdown' | 'excerpt' | 'category' | 'tags'

interface ArticleForm {
  contentType: ContentType
  coverUrl: string
  title: string
  slug: string
  markdown: string
  excerpt: string
  categoryName: string
  tagsText: string
}

const SLUG_PATTERN = /^[a-z0-9]+(-[a-z0-9]+)*$/
const MAX_TITLE = 150
const MAX_SLUG = 120
const MAX_MARKDOWN = MAX_MARKDOWN_CHARS
const MAX_EXCERPT = 300
const MAX_CATEGORY = 40
const MAX_TAGS = 12
const MAX_TAG_NAME = 40

const AUTOSAVE_DELAY_MS = 1200
const AUTOSAVE_FOLLOW_UP_MS = 250

const { t, formatDateTime } = useI18n()
const { te } = useEditorI18n()
const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

const headingRef = ref<HTMLElement | null>(null)
const formRef = ref<FormInstance>()
const loading = ref(false)
const loaded = ref(false)
const notFound = ref(false)
const loadError = ref<unknown>(null)
const submitError = ref<unknown>(null)
const serverSlugError = ref<string | null>(null)
const successMessage = ref<string | null>(null)
const submitting = ref<SubmitAction | null>(null)
const lastAction = ref<SubmitAction>('save')
const intent = ref<SubmitAction>('save')
const baseline = ref('')
const article = ref<AdminArticleDetail | null>(null)
const previewOpen = ref(false)
const isCreateRoute = computed(() => route.name === 'article-new')

const form = reactive<ArticleForm>({
  contentType: 'ARTICLE',
  coverUrl: '',
  title: '',
  slug: '',
  markdown: '',
  excerpt: '',
  categoryName: '',
  tagsText: '',
})

const categories = ref<string[]>([])
const categoryError = ref(false)
watch(() => [form.contentType, auth.token] as const, async ([contentType, token], _, cleanup) => {
  categories.value = []
  categoryError.value = false
  if (!token) return
  let stale = false
  cleanup(() => { stale = true })
  try {
    const names: string[] = []
    for (let page = 1; ; page++) {
      const result = await listAdminTerms('categories', { page, size: 20, contentType }, token)
      if (stale) return
      names.push(...result.items.map(item => item.name))
      if (!result.items.length || names.length >= result.total) break
    }
    categories.value = names
  } catch {
    if (!stale) categoryError.value = true
  }
}, { immediate: true })

let requestSeq = 0
let skipNextRouteInit = false
let submitLocked = false

const autosaveState = ref<AutosaveState>('idle')
const autosaveSavedAt = ref<string | null>(null)
const autosaveError = ref<unknown>(null)
let autosaveTimer: number | null = null
let autosaveEpoch = 0
let autosaveToken = 0
let autosaveInFlight: Promise<void> | null = null
let disposed = false

const currentStatus = computed<ArticleStatus>(() => article.value?.status ?? 'DRAFT')
const privatePreview = computed(() =>
  loaded.value && auth.hasSession && article.value?.status === 'PRIVATE' ? article.value : null,
)

watch([privatePreview, () => route.query.preview], ([detail, preview], [previous, previousPreview]) => {
  if (!detail) previewOpen.value = false
  else if (preview === '1' && (previousPreview !== '1' || detail.id !== previous?.id)) previewOpen.value = true
})

function closePrivatePreview(): void {
  if (route.query.preview !== '1') return
  const query = { ...route.query }
  delete query.preview
  void router.replace({ query })
}

const publishedUrl = computed(() =>
  article.value?.status === 'PUBLISHED' ? publicArticleUrl(article.value.slug, article.value.contentType) : null,
)

const parsedTags = computed(() => parseTagNames(form.tagsText))

const metaHint = computed(() => {
  if (!article.value) return te('meta.newHint')
  if (currentStatus.value === 'PRIVATE') return t('articles.editor.privateHint')
  return currentStatus.value === 'PUBLISHED'
    ? te('meta.publishedHint')
    : te('meta.draftHint')
})

function codePointLength(value: string): number {
  return Array.from(value).length
}

function parseTagNames(raw: string): string[] {
  const seen = new Set<string>()
  const result: string[] = []
  for (const part of raw.split(/[,，\n、]/)) {
    const name = part.trim()
    if (!name || seen.has(name)) continue
    seen.add(name)
    result.push(name)
  }
  return result
}

function formSignature(): string {
  return JSON.stringify({
    contentType: form.contentType,
    coverUrl: form.coverUrl,
    title: form.title,
    slug: form.slug,
    markdown: form.markdown,
    excerpt: form.excerpt,
    categoryName: form.categoryName,
    tags: parseTagNames(form.tagsText),
  })
}

const isDirty = computed(() => loaded.value && baseline.value !== formSignature())

const draftIssue = computed<DraftIssue | null>(() => {
  const title = form.title.trim()
  if (title === '' || codePointLength(title) > MAX_TITLE) return 'title'
  if (form.slug === '' || form.slug.length > MAX_SLUG || !SLUG_PATTERN.test(form.slug)) {
    return 'slug'
  }
  if (codePointLength(form.markdown) > MAX_MARKDOWN) return 'markdown'
  if (codePointLength(form.excerpt.trim()) > MAX_EXCERPT) return 'excerpt'
  if (codePointLength(form.categoryName.trim()) > MAX_CATEGORY) return 'category'
  const tags = parseTagNames(form.tagsText)
  if (tags.length > MAX_TAGS || tags.some((tag) => codePointLength(tag) > MAX_TAG_NAME)) {
    return 'tags'
  }
  return null
})

function resetBaseline(): void {
  baseline.value = formSignature()
}

function resetForm(): void {
  form.coverUrl = ''
  form.contentType = route.query.contentType === 'NOTE' ? 'NOTE' : 'ARTICLE'
  form.title = ''
  form.slug = ''
  form.markdown = ''
  form.excerpt = ''
  form.categoryName = ''
  form.tagsText = ''
}

function targetStatus(action: SubmitAction): ArticleStatus {
  if (action === 'publish') return 'PUBLISHED'
  if (action === 'withdraw') return 'DRAFT'
  if (action === 'privatize') return 'PRIVATE'
  return currentStatus.value
}

const rules = computed<FormRules<ArticleForm>>(() => {
  const willPublish = targetStatus(intent.value) === 'PUBLISHED'
  return {
    title: [
      {
        required: true,
        whitespace: true,
        message: t('articles.editor.validation.titleRequired'),
        trigger: ['blur', 'change'],
      },
      {
        validator: (_rule, value, callback) => {
          const text = typeof value === 'string' ? value.trim() : ''
          if (codePointLength(text) > MAX_TITLE) {
            callback(new Error(t('articles.editor.validation.titleMax')))
            return
          }
          callback()
        },
        trigger: ['blur', 'change'],
      },
    ],
    slug: [
      {
        required: true,
        message: t('articles.editor.validation.slugRequired'),
        trigger: ['blur', 'change'],
      },
      {
        pattern: SLUG_PATTERN,
        message: t('articles.editor.validation.slugFormat'),
        trigger: ['blur', 'change'],
      },
      {
        max: MAX_SLUG,
        message: t('articles.editor.validation.slugMax'),
        trigger: ['blur', 'change'],
      },
    ],
    markdown: [
      {
        validator: (_rule, value, callback) => {
          const text = typeof value === 'string' ? value : ''
          if (codePointLength(text) > MAX_MARKDOWN) {
            callback(new Error(t('articles.editor.validation.markdownMax')))
            return
          }
          if (willPublish && text.trim() === '') {
            callback(new Error(t('articles.editor.validation.markdownRequired')))
            return
          }
          callback()
        },
        trigger: ['blur', 'change'],
      },
    ],
    excerpt: [
      {
        validator: (_rule, value, callback) => {
          const text = typeof value === 'string' ? value.trim() : ''
          if (codePointLength(text) > MAX_EXCERPT) {
            callback(new Error(t('articles.editor.validation.excerptMax')))
            return
          }
          callback()
        },
        trigger: ['blur', 'change'],
      },
    ],
    categoryName: [
      {
        validator: (_rule, value, callback) => {
          const text = typeof value === 'string' ? value.trim() : ''
          if (codePointLength(text) > MAX_CATEGORY) {
            callback(new Error(t('articles.editor.validation.categoryMax')))
            return
          }
          callback()
        },
        trigger: ['blur', 'change'],
      },
    ],
    tagsText: [
      {
        validator: (_rule, value, callback) => {
          const tags = parseTagNames(typeof value === 'string' ? value : '')
          if (tags.length > MAX_TAGS) {
            callback(new Error(t('articles.editor.validation.tagsMax')))
            return
          }
          if (tags.some((tag) => codePointLength(tag) > MAX_TAG_NAME)) {
            callback(new Error(t('articles.editor.validation.tagMax')))
            return
          }
          callback()
        },
        trigger: ['blur', 'change'],
      },
    ],
  }
})

function applyDetail(detail: AdminArticleDetail, keepExcerptBlank = false): void {
  article.value = detail
  form.title = detail.title
  form.slug = detail.slug
  form.markdown = detail.markdown
  form.excerpt = keepExcerptBlank ? '' : detail.excerpt
  form.coverUrl = detail.coverUrl
  form.contentType = detail.contentType
  form.categoryName = detail.category?.name ?? ''
  form.tagsText = detail.tags.map((tag) => tag.name).join(', ')
}

function applySaved(saved: AdminArticleDetail, submittedExcerptBlank: boolean): void {
  article.value = saved
  form.title = saved.title
  form.slug = saved.slug
  form.markdown = saved.markdown
  if (submittedExcerptBlank) form.excerpt = ''
  else form.excerpt = saved.excerpt
  form.coverUrl = saved.coverUrl
  form.contentType = saved.contentType
  form.categoryName = saved.category?.name ?? ''
  form.tagsText = saved.tags.map((tag) => tag.name).join(', ')
  resetBaseline()
}

function buildInput(status: ArticleStatus): ArticleEditInput {
  const categoryName = form.categoryName.trim()
  return {
    contentType: form.contentType,
    coverUrl: form.coverUrl,
    title: form.title.trim(),
    slug: form.slug,
    markdown: form.markdown,
    excerpt: form.excerpt.trim(),
    categoryName: categoryName === '' ? null : categoryName,
    tagNames: parseTagNames(form.tagsText),
    status,
  }
}

function clearAutosaveTimer(): void {
  if (autosaveTimer !== null) {
    window.clearTimeout(autosaveTimer)
    autosaveTimer = null
  }
}

function invalidateAutosave(): void {
  clearAutosaveTimer()
  autosaveEpoch += 1
  autosaveInFlight = null
  autosaveState.value = 'idle'
  autosaveSavedAt.value = null
  autosaveError.value = null
}

function autosaveEligible(): boolean {
  return (
    !disposed &&
    loaded.value &&
    !loading.value &&
    !notFound.value &&
    !loadError.value &&
    currentStatus.value === 'DRAFT' &&
    isDirty.value &&
    draftIssue.value === null &&
    submitting.value === null &&
    !submitLocked
  )
}

function scheduleAutosave(delay = AUTOSAVE_DELAY_MS): void {
  clearAutosaveTimer()
  if (!autosaveEligible()) return
  if (autosaveState.value !== 'saving') {
    autosaveState.value = 'waiting'
    autosaveError.value = null
  }
  const epoch = autosaveEpoch
  autosaveTimer = window.setTimeout(() => {
    autosaveTimer = null
    if (epoch !== autosaveEpoch) return
    void runAutosave()
  }, delay)
}

async function runAutosave(): Promise<void> {
  if (!autosaveEligible()) return
  if (autosaveInFlight) return

  const token = auth.token
  if (!token) return

  clearAutosaveTimer()
  const epoch = autosaveEpoch
  const targetId = article.value?.id ?? null
  const snapshotInput = buildInput('DRAFT')
  const snapshotSignature = formSignature()
  const reqToken = ++autosaveToken
  autosaveError.value = null
  autosaveState.value = 'saving'

  const request = (async () => {
    try {
      const saved = targetId
        ? await updateAdminArticle(targetId, snapshotInput, token)
        : await createAdminArticle(snapshotInput, token)
      if (disposed || epoch !== autosaveEpoch) return
      if (saved.status !== 'DRAFT') return

      if (targetId === null) {
        article.value = saved
        baseline.value = snapshotSignature
        autosaveSavedAt.value = saved.updatedAt ?? new Date().toISOString()
        autosaveState.value = 'saved'
        skipNextRouteInit = true
        try {
          await router.replace({ name: 'article-edit', params: { id: saved.id } })
        } catch {
          skipNextRouteInit = false
        }
        if (disposed || epoch !== autosaveEpoch) return
      } else {
        // Refresh persisted metadata only; never overwrite input edited after the snapshot.
        if (article.value && article.value.id === saved.id) {
          article.value = { ...article.value, ...saved }
        }
        baseline.value = snapshotSignature
        autosaveSavedAt.value = saved.updatedAt ?? new Date().toISOString()
        autosaveState.value = 'saved'
      }

      if (epoch === autosaveEpoch && !disposed && autosaveEligible()) {
        scheduleAutosave(AUTOSAVE_FOLLOW_UP_MS)
      }
    } catch (error) {
      if (disposed || epoch !== autosaveEpoch) return
      if (error instanceof ApiError && error.status === 401) return
      autosaveError.value = error
      autosaveState.value = 'error'
    } finally {
      if (reqToken === autosaveToken) autosaveInFlight = null
    }
  })()

  autosaveInFlight = request
  await request
}

function retryAutosave(): void {
  if (submitting.value !== null || submitLocked) return
  clearAutosaveTimer()
  autosaveError.value = null
  void runAutosave()
}

async function focusHeading(): Promise<void> {
  await nextTick()
  headingRef.value?.focus({ preventScroll: true })
}

async function initialize(): Promise<void> {
  const seq = ++requestSeq
  invalidateAutosave()
  loading.value = false
  loadError.value = null
  notFound.value = false
  submitError.value = null
  serverSlugError.value = null
  successMessage.value = null
  submitting.value = null
  loaded.value = false

  if (isCreateRoute.value) {
    article.value = null
    resetForm()
    loaded.value = true
    resetBaseline()
    void focusHeading()
    return
  }

  const rawId = typeof route.params.id === 'string' ? route.params.id : ''
  if (!/^\d+$/.test(rawId)) {
    loading.value = false
    notFound.value = true
    void focusHeading()
    return
  }

  const token = auth.token
  if (!token) return

  loading.value = true
  try {
    const detail = await getAdminArticle(rawId, token)
    if (seq !== requestSeq) return
    applyDetail(detail)
    loaded.value = true
    resetBaseline()
    await focusHeading()
  } catch (error) {
    if (seq !== requestSeq) return
    if (error instanceof ApiError && error.status === 401) return
    if (error instanceof ApiError && (error.status === 404 || error.status === 400)) {
      notFound.value = true
    } else {
      loadError.value = error
    }
    void focusHeading()
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

watch(
  [() => route.name, () => route.params.id],
  () => {
    if (skipNextRouteInit) {
      skipNextRouteInit = false
      return
    }
    void initialize()
  },
  { immediate: true },
)

watch(isDirty, (dirty) => {
  if (dirty) successMessage.value = null
})

watch(
  () => [form.contentType, form.coverUrl, form.title, form.slug, form.markdown, form.excerpt, form.categoryName, form.tagsText],
  () => {
    if (!loaded.value || disposed) return
    if (currentStatus.value !== 'DRAFT') {
      clearAutosaveTimer()
      return
    }
    if (!isDirty.value) {
      clearAutosaveTimer()
      if (autosaveState.value === 'waiting' || autosaveState.value === 'error') {
        autosaveState.value = autosaveSavedAt.value ? 'saved' : 'idle'
        autosaveError.value = null
      }
      return
    }
    if (draftIssue.value !== null) {
      clearAutosaveTimer()
      if (autosaveState.value === 'waiting') autosaveState.value = 'idle'
      return
    }
    if (submitting.value !== null || submitLocked) return
    scheduleAutosave()
  },
)

function confirmWithdraw(action: 'withdraw' | 'privatize'): Promise<boolean> {
  const makePrivate = action === 'privatize'
  return ElMessageBox.confirm(
    t(makePrivate ? 'articles.editor.privateConfirm.message' : 'articles.editor.withdrawConfirm.message'),
    t(makePrivate ? 'articles.editor.privateConfirm.title' : 'articles.editor.withdrawConfirm.title'),
    {
      type: 'warning',
      confirmButtonText: t(makePrivate ? 'articles.editor.actions.savePrivate' : 'articles.editor.withdrawConfirm.confirm'),
      cancelButtonText: t('articles.editor.withdrawConfirm.cancel'),
      distinguishCancelAndClose: true,
      closeOnClickModal: false,
      autofocus: false,
    },
  )
    .then(() => true)
    .catch(() => false)
}

function confirmDiscardChanges(): Promise<boolean> {
  return ElMessageBox.confirm(
    t('articles.editor.unsaved.message'),
    t('articles.editor.unsaved.title'),
    {
      type: 'warning',
      confirmButtonText: t('articles.editor.unsaved.confirm'),
      cancelButtonText: t('articles.editor.unsaved.cancel'),
      distinguishCancelAndClose: true,
      closeOnClickModal: false,
      autofocus: false,
    },
  )
    .then(() => true)
    .catch(() => false)
}

function successMessageFor(action: SubmitAction, saved: AdminArticleDetail): string {
  if (action === 'withdraw' && currentStatus.value === 'PUBLISHED') return t('articles.editor.success.withdrawn')
  if (action === 'publish') return t('articles.editor.success.published')
  if (saved.status === 'PRIVATE') return t('articles.editor.success.privateSaved')
  return saved.status === 'PUBLISHED'
    ? t('articles.editor.success.updated')
    : t('articles.editor.success.draftSaved')
}

function handleSlugInput(): void {
  if (serverSlugError.value) serverSlugError.value = null
}

function handleRetry(): void {
  if (submitting.value === null) void submit(lastAction.value, true)
}

function handleMarkdownBlur(): void {
  const formElement = formRef.value
  if (!formElement) return
  void Promise.resolve(formElement.validateField('markdown')).catch(() => {})
}

async function submit(action: SubmitAction, withdrawConfirmed = false): Promise<void> {
  if (submitLocked || submitting.value !== null) return
  submitLocked = true

  try {
    if ((action === 'withdraw' || action === 'privatize') && currentStatus.value === 'PUBLISHED' && !withdrawConfirmed) {
      const confirmed = await confirmWithdraw(action)
      if (!confirmed) return
    }

    submitError.value = null
    serverSlugError.value = null
    successMessage.value = null
    intent.value = action
    await nextTick()

    if (formRef.value) {
      const valid = await formRef.value.validate().catch(() => false)
      if (!valid) return
    }

    let token = auth.token
    if (!token) return

    lastAction.value = action
    clearAutosaveTimer()
    const pendingAutosave = autosaveInFlight
    submitting.value = action
    if (pendingAutosave) {
      try {
        await pendingAutosave
      } catch {
        // Autosave failures are surfaced through the autosave status; manual submit continues.
      }
    }
    if (disposed) return
    token = auth.token
    if (!token) return

    const current = article.value
    const wasEditing = current !== null
    const status = targetStatus(action)
    const input = buildInput(status)

    try {
      const saved = current
        ? await updateAdminArticle(current.id, input, token)
        : await createAdminArticle(input, token)
      if (disposed) return
      if (current?.status === 'PUBLISHED' && saved.status !== 'PUBLISHED') {
        window.dispatchEvent(new Event('public-content-saved'))
      }
      const message = successMessageFor(action, saved)
      applySaved(saved, input.excerpt === '')
      clearAutosaveTimer()
      autosaveError.value = null
      if (saved.status === 'DRAFT') {
        autosaveSavedAt.value = saved.updatedAt
        autosaveState.value = 'saved'
      } else {
        autosaveSavedAt.value = null
        autosaveState.value = 'idle'
      }
      successMessage.value = message

      if (!wasEditing) {
        skipNextRouteInit = true
        try {
          await router.replace({ name: 'article-edit', params: { id: saved.id } })
        } catch {
          skipNextRouteInit = false
        }
      }
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) return
      submitting.value = null
      clearAutosaveTimer()
      autosaveState.value = 'idle'
      autosaveError.value = null
      submitError.value = error
      if (error instanceof ApiError && error.code === 'SLUG_CONFLICT') {
        serverSlugError.value = t('articles.editor.slugConflict')
        await nextTick()
        const slugInput = document.getElementById('article-slug')
        if (slugInput instanceof HTMLInputElement) slugInput.focus()
      }
    } finally {
      submitting.value = null
    }
  } finally {
    submitLocked = false
  }
}

function goBackToList(): void {
  void router.push({ name: 'articles' })
}

function openNewArticle(): void {
  void router.push({ name: 'article-new' })
}

function isSubmitting(): boolean {
  return submitLocked || submitting.value !== null
}

onBeforeRouteUpdate(async (to, from) => {
  // 同一 article-edit 路由记录复用组件时，仅在文章 id 变化时处理；
  // 仅查询参数/哈希变化、创建后 replace（article-new → article-edit）与过期回登录不拦截。
  if (to.name !== 'article-edit' || from.name !== 'article-edit') return true
  if (String(to.params.id) === String(from.params.id)) return true
  if (isSubmitting()) {
    ElMessage.warning(t('articles.editor.busyNavigation'))
    return false
  }
  if (!isDirty.value) {
    invalidateAutosave()
    return true
  }
  if (!auth.hasSession || auth.isExpired()) {
    invalidateAutosave()
    return true
  }
  const confirmed = await confirmDiscardChanges()
  if (!confirmed) return false
  invalidateAutosave()
  return true
})

onBeforeRouteLeave(async (to) => {
  const postCreateReplace = skipNextRouteInit && to.name === 'article-edit'
  if (postCreateReplace) return true
  const authRedirect = to.name === 'login' || !auth.hasSession || auth.isExpired()
  if (isSubmitting() && !authRedirect) {
    ElMessage.warning(t('articles.editor.busyNavigation'))
    return false
  }
  if (!isDirty.value) {
    invalidateAutosave()
    return true
  }
  if (!auth.hasSession || auth.isExpired()) {
    invalidateAutosave()
    return true
  }
  const confirmed = await confirmDiscardChanges()
  if (!confirmed) return false
  invalidateAutosave()
  return true
})

function handleBeforeUnload(event: BeforeUnloadEvent): void {
  if (!isDirty.value) return
  event.preventDefault()
  event.returnValue = ''
}

onMounted(() => {
  window.addEventListener('beforeunload', handleBeforeUnload)
  void focusHeading()
})

onBeforeUnmount(() => {
  disposed = true
  autosaveEpoch += 1
  clearAutosaveTimer()
  autosaveInFlight = null
  window.removeEventListener('beforeunload', handleBeforeUnload)
})
</script>

<template>
  <div class="editor-page">
    <header class="page-head">
      <div class="page-head__top">
        <el-button class="back-button" @click="goBackToList">
          <el-icon aria-hidden="true">
            <ArrowLeft />
          </el-icon>
          <span>{{ t('articles.editor.backToList') }}</span>
        </el-button>
      </div>
      <div class="page-head__title-row">
        <div>
          <p class="page-eyebrow">{{ t('articles.editor.eyebrow') }}</p>
          <h1 ref="headingRef" class="page-title" tabindex="-1">
            {{ isCreateRoute ? t('articles.editor.titleNew') : t('articles.editor.titleEdit') }}
          </h1>
        </div>
        <ArticleStatusTag v-if="loaded && article" :status="article.status" />
      </div>
      <p class="page-subtitle">
        {{
          isCreateRoute
            ? t('articles.editor.subtitleNew')
            : t('articles.editor.subtitleEdit')
        }}
      </p>
    </header>

    <div v-if="loading" class="state-panel glass-surface" role="status" aria-live="polite">
      <el-icon class="spin" :size="22" aria-hidden="true">
        <Loading />
      </el-icon>
      <p class="state-title">{{ t('articles.editor.loading') }}</p>
    </div>

    <div v-else-if="notFound" class="state-panel glass-surface" role="status">
      <h2 class="state-title">{{ t('articles.editor.notFound.title') }}</h2>
      <p class="state-description">{{ t('articles.editor.notFound.description') }}</p>
      <div class="state-actions">
        <el-button type="primary" class="state-action" @click="goBackToList">
          {{ t('articles.editor.notFound.back') }}
        </el-button>
        <el-button class="state-action" @click="openNewArticle">
          {{ t('articles.editor.notFound.create') }}
        </el-button>
      </div>
    </div>

    <div v-else-if="loadError" class="state-panel glass-surface">
      <ErrorNotice
        variant="panel"
        :error="loadError"
        :title="t('articles.editor.loadError.title')"
        :description="t('articles.editor.loadError.description')"
        show-retry
        :retrying="loading"
        :retry-label="t('common.retry')"
        @retry="initialize"
      />
      <el-button class="state-action" @click="goBackToList">
        {{ t('articles.editor.notFound.back') }}
      </el-button>
    </div>

    <div v-else class="editor-layout">
      <el-card class="glass-card editor-card" shadow="never">
        <h2 class="section-title">{{ t('articles.editor.formTitle') }}</h2>

        <el-form
          ref="formRef"
          class="editor-form"
          :model="form"
          :rules="rules"
          label-position="top"
          size="large"
          :disabled="submitting !== null"
          :aria-busy="submitting !== null"
          @submit.prevent
        >
          <div class="form-grid">
            <el-form-item :label="t('section.label')">
              <el-radio-group v-model="form.contentType" @change="form.categoryName = ''">
                <el-radio-button value="ARTICLE">{{ t('section.article') }}</el-radio-button>
                <el-radio-button value="NOTE">{{ t('section.note') }}</el-radio-button>
              </el-radio-group>
            </el-form-item>
            <el-form-item
              :label="t('section.category')"
              prop="categoryName"
            >
              <el-select
                id="article-category"
                v-model="form.categoryName"
                filterable allow-create default-first-option clearable
                :placeholder="t('section.placeholder')"
              >
                <el-option v-for="item in categories" :key="item" :value="item" :label="item" />
              </el-select>
              <small>{{ t(categoryError ? 'section.failed' : 'section.hint') }}</small>
            </el-form-item>
          </div>
          <el-form-item :label="t('articles.editor.fields.title.label')" prop="title">
            <el-input
              id="article-title"
              v-model="form.title"
              name="title"
              maxlength="150"
              autocomplete="off"
              :placeholder="t('articles.editor.fields.title.placeholder')"
              aria-required="true"
            />
          </el-form-item>

          <el-form-item
            :label="t('articles.editor.fields.slug.label')"
            prop="slug"
            :error="serverSlugError ?? undefined"
          >
            <el-input
              id="article-slug"
              v-model="form.slug"
              name="slug"
              maxlength="120"
              autocomplete="off"
              autocapitalize="none"
              spellcheck="false"
              :placeholder="t('articles.editor.fields.slug.placeholder')"
              aria-required="true"
              @input="handleSlugInput"
            />
            <p class="field-hint">{{ t('articles.editor.fields.slug.hint') }}</p>
          </el-form-item>

          <el-form-item :label="t('section.cover')">
            <CoverField v-model="form.coverUrl" />
          </el-form-item>

          <el-form-item
            class="markdown-field"
            :label="t('articles.editor.fields.markdown.label')"
            prop="markdown"
          >
            <MarkdownWorkbench
              v-model="form.markdown"
              :folder="form.contentType"
              :disabled="submitting !== null"
              :slug="form.slug"
              :title="form.title"
              @blur="handleMarkdownBlur"
            />
          </el-form-item>

          <div class="autosave-slot">
            <AutosaveStatus
              v-if="currentStatus !== 'PRIVATE'"
              :state="autosaveState"
              :is-dirty="isDirty"
              :is-published="currentStatus === 'PUBLISHED'"
              :is-invalid="draftIssue !== null"
              :saved-at="autosaveSavedAt"
              :error="autosaveError"
              :manual-busy="submitting !== null"
              @retry="retryAutosave"
            />
          </div>

          <el-form-item :label="t('articles.editor.fields.excerpt.label')" prop="excerpt">
            <el-input
              id="article-excerpt"
              v-model="form.excerpt"
              name="excerpt"
              type="textarea"
              :rows="3"
              resize="vertical"
              maxlength="300"
              show-word-limit
              autocomplete="off"
              :placeholder="t('articles.editor.fields.excerpt.placeholder')"
            />
            <p class="field-hint">{{ t('articles.editor.fields.excerpt.hint') }}</p>
            <p v-if="form.excerpt.trim() === '' && article?.excerpt" class="field-hint auto-excerpt">
              {{ t('articles.editor.autoExcerpt', { excerpt: article.excerpt }) }}
            </p>
          </el-form-item>

          <el-form-item :label="t('articles.editor.fields.tags.label')" prop="tagsText">
            <el-input
              id="article-tags"
              v-model="form.tagsText"
              name="tags"
              autocomplete="off"
              :placeholder="t('articles.editor.fields.tags.placeholder')"
            />
            <p class="field-hint">{{ t('articles.editor.fields.tags.hint') }}</p>
            <div v-if="parsedTags.length > 0" class="tag-preview">
              <p class="field-hint">{{ t('articles.editor.tagsParsed', { count: parsedTags.length }) }}</p>
              <ul class="tag-list">
                <li v-for="tag in parsedTags" :key="tag">
                  <el-tag class="term-tag" effect="plain">{{ tag }}</el-tag>
                </li>
              </ul>
            </div>
          </el-form-item>
        </el-form>

        <el-alert
          v-if="successMessage"
          class="form-feedback"
          type="success"
          :closable="false"
          show-icon
          :title="successMessage"
          role="status"
        />

        <ErrorNotice
          v-if="submitError"
          class="form-feedback"
          :error="submitError"
          :title="t('articles.editor.errorTitle')"
          :description="t('articles.editor.errorDescription')"
          :show-retry="isRetryableError(submitError)"
          :retrying="submitting !== null"
          :retry-label="t('articles.editor.actions.retry')"
          @retry="handleRetry"
        />

        <div class="editor-actions">
          <div class="editor-actions__links">
            <el-button class="action-button" :disabled="submitting !== null" @click="goBackToList">
              {{ t('articles.editor.actions.back') }}
            </el-button>
            <a
              v-if="publishedUrl && article"
              class="public-link action-button"
              :href="publishedUrl"
              target="_blank"
              rel="noopener noreferrer"
              :aria-label="t('articles.editor.viewPublishedAria', { title: article.title })"
            >
              <el-icon aria-hidden="true">
                <View />
              </el-icon>
              <span>{{ t('articles.editor.viewPublished') }}</span>
            </a>
            <el-button v-if="privatePreview" class="action-button" @click="previewOpen = true">
              <el-icon aria-hidden="true"><View /></el-icon>
              <span>{{ t('articles.editor.previewPrivate') }}</span>
            </el-button>
          </div>

          <div class="editor-actions__primary">
            <el-button
              v-if="currentStatus !== 'PRIVATE'"
              class="action-button"
              :loading="submitting === 'privatize'"
              :disabled="submitting !== null"
              @click="submit('privatize')"
            >
              {{ t('articles.editor.actions.savePrivate') }}
            </el-button>
            <el-button
              v-else
              class="action-button"
              :loading="submitting === 'withdraw'"
              :disabled="submitting !== null"
              @click="submit('withdraw')"
            >
              {{ t('articles.editor.actions.moveToDraft') }}
            </el-button>
            <template v-if="currentStatus === 'PUBLISHED'">
              <el-button
                class="action-button withdraw-button"
                :loading="submitting === 'withdraw'"
                :disabled="submitting !== null"
                @click="submit('withdraw')"
              >
                {{
                  submitting === 'withdraw'
                    ? t('articles.editor.actions.withdrawing')
                    : t('articles.editor.actions.withdraw')
                }}
              </el-button>
              <el-button
                type="primary"
                class="action-button"
                :loading="submitting === 'save'"
                :disabled="submitting !== null"
                @click="submit('save')"
              >
                {{
                  submitting === 'save'
                    ? t('articles.editor.actions.savingChanges')
                    : t('articles.editor.actions.saveChanges')
                }}
              </el-button>
            </template>
            <template v-else>
              <el-button
                class="action-button"
                :loading="submitting === 'save'"
                :disabled="submitting !== null"
                @click="submit('save')"
              >
                {{
                  currentStatus === 'PRIVATE'
                    ? t(submitting === 'save' ? 'articles.editor.actions.savingChanges' : 'articles.editor.actions.saveChanges')
                    : t(submitting === 'save' ? 'articles.editor.actions.savingDraft' : 'articles.editor.actions.saveDraft')
                }}
              </el-button>
              <el-button
                type="primary"
                class="action-button"
                :loading="submitting === 'publish'"
                :disabled="submitting !== null"
                @click="submit('publish')"
              >
                {{
                  submitting === 'publish'
                    ? t('articles.editor.actions.publishing')
                    : t('articles.editor.actions.publish')
                }}
              </el-button>
            </template>
          </div>
        </div>
      </el-card>

      <aside class="editor-side">
        <el-card class="glass-card meta-card" shadow="never">
          <h2 class="section-title">{{ t('articles.editor.meta.title') }}</h2>
          <dl class="meta-list">
            <div class="meta-row">
              <dt>{{ t('articles.editor.meta.status') }}</dt>
              <dd><ArticleStatusTag :status="currentStatus" /></dd>
            </div>
            <template v-if="article">
              <div class="meta-row">
                <dt>{{ t('articles.list.item.slug') }}</dt>
                <dd class="mono">{{ article.slug }}</dd>
              </div>
              <div class="meta-row">
                <dt>{{ t('articles.editor.meta.updatedAt') }}</dt>
                <dd class="numeric">{{ formatDateTime(article.updatedAt) }}</dd>
              </div>
              <div class="meta-row">
                <dt>{{ t('articles.editor.meta.publishedAt') }}</dt>
                <dd class="numeric">
                  {{
                    article.publishedAt
                      ? formatDateTime(article.publishedAt)
                      : t('articles.editor.meta.unpublished')
                  }}
                </dd>
              </div>
              <div class="meta-row">
                <dt>{{ t('articles.editor.meta.viewCount') }}</dt>
                <dd class="numeric">{{ article.viewCount }}</dd>
              </div>
            </template>
          </dl>
          <p class="side-hint">{{ metaHint }}</p>
        </el-card>
      </aside>
    </div>
    <el-dialog
      v-if="privatePreview"
      v-model="previewOpen"
      :title="privatePreview.title"
      width="min(48rem, calc(100vw - 2rem))"
      destroy-on-close
      @close="closePrivatePreview"
    >
      <ArticleStatusTag status="PRIVATE" />
      <MarkdownPreview :source="privatePreview.markdown" />
    </el-dialog>
  </div>
</template>

<style scoped>
.editor-page {
  display: flex;
  flex-direction: column;
  gap: clamp(1rem, 2.5vw, 1.5rem);
}

.page-head {
  display: flex;
  flex-direction: column;
  gap: 0.45rem;
}

.page-head__top {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
}

.page-head__title-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem 1rem;
}

.page-eyebrow {
  color: var(--accent);
  font-size: 0.875rem;
  font-weight: 600;
  letter-spacing: 0.1em;
}

.page-title {
  font-size: clamp(1.75rem, 4vw, 2.25rem);
  letter-spacing: 0.01em;
}

.page-title:focus {
  outline: none;
}

.page-subtitle {
  color: var(--muted);
  font-size: 0.9375rem;
  line-height: 1.65;
}

.back-button,
.action-button,
.state-action {
  min-height: 2.75rem;
  border-radius: 999px;
}

.back-button :deep(.el-icon),
.action-button :deep(.el-icon) {
  margin-right: 0.35rem;
}

.state-panel {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 0.625rem;
  padding: clamp(1.75rem, 5vw, 3rem) clamp(1.25rem, 4vw, 2rem);
  text-align: center;
}

.state-panel :deep(.error-notice) {
  width: 100%;
  max-width: 42rem;
  text-align: left;
}

.state-title {
  font-size: 1.25rem;
  line-height: 1.4;
}

.state-description {
  max-width: 34rem;
  color: var(--muted);
  font-size: 0.9375rem;
  line-height: 1.65;
}

.state-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 0.5rem;
  margin-top: 0.5rem;
}

.state-actions :deep(.el-button) {
  margin-left: 0;
}

.state-action {
  margin-top: 0.5rem;
}

.editor-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: clamp(1rem, 2.5vw, 1.5rem);
  align-items: start;
}

@media (min-width: 82rem) {
  .editor-layout {
    grid-template-columns: minmax(0, 1fr) 19rem;
  }

  .editor-side {
    position: sticky;
    top: 5.25rem;
  }
}

.section-title {
  font-size: 1.25rem;
  line-height: 1.35;
}

.editor-form {
  margin-top: 1.25rem;
}

.editor-form :deep(.el-form-item) {
  margin-bottom: 1.375rem;
}

.markdown-field {
  margin-bottom: 0.625rem !important;
}

.markdown-field :deep(.el-form-item__content) {
  display: block;
  min-width: 0;
}

.autosave-slot {
  margin-bottom: 1.25rem;
}

.field-hint {
  flex: 0 0 100%;
  margin-top: 0.375rem;
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.55;
}

.auto-excerpt {
  overflow-wrap: anywhere;
}

.form-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 0 1.25rem;
}

@media (min-width: 48rem) {
  .form-grid {
    grid-template-columns: minmax(0, 0.8fr) minmax(0, 1.2fr);
  }
}

.tag-preview {
  display: flex;
  flex: 0 0 100%;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.375rem 0.75rem;
  margin-top: 0.25rem;
}

.tag-preview .field-hint {
  flex: 0 0 100%;
  margin-top: 0;
}

.tag-list {
  display: flex;
  flex-wrap: wrap;
  gap: 0.375rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.term-tag {
  --el-tag-bg-color: color-mix(in srgb, var(--accent) 8%, transparent);
  --el-tag-border-color: color-mix(in srgb, var(--edge) 85%, transparent);
  --el-tag-text-color: var(--ink);
  height: auto;
  padding: 0.125rem 0.5rem;
  border-radius: 999px;
  line-height: 1.4;
}

.form-feedback {
  margin-top: 0.25rem;
}

.editor-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem 1rem;
  margin-top: 1.25rem;
  padding-top: 1.25rem;
  border-top: 1px solid color-mix(in srgb, var(--edge) 55%, transparent);
}

.editor-actions__links,
.editor-actions__primary {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.5rem;
}

.editor-actions :deep(.el-button) {
  margin-left: 0;
}

.public-link {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 0 1rem;
  border: 1px solid color-mix(in srgb, var(--accent) 40%, var(--edge));
  background-color: color-mix(in srgb, var(--accent) 8%, transparent);
  color: var(--accent);
  font-size: 0.9375rem;
  font-weight: 600;
  line-height: 1.2;
  text-decoration: none;
  transition:
    background-color var(--duration) ease,
    border-color var(--duration) ease,
    color var(--duration) ease;
}

.public-link:hover {
  border-color: var(--accent);
  background-color: color-mix(in srgb, var(--accent) 16%, transparent);
}

.public-link:focus-visible {
  outline: 3px solid var(--accent);
  outline-offset: 2px;
}

.withdraw-button {
  --el-button-text-color: var(--danger);
  --el-button-border-color: color-mix(in srgb, var(--danger) 45%, var(--edge));
  --el-button-bg-color: transparent;
  --el-button-hover-text-color: var(--danger);
  --el-button-hover-border-color: var(--danger);
  --el-button-hover-bg-color: color-mix(in srgb, var(--danger) 8%, transparent);
  --el-button-active-text-color: var(--danger);
  --el-button-active-border-color: var(--danger);
  --el-button-active-bg-color: color-mix(in srgb, var(--danger) 12%, transparent);
}

.meta-list {
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
  margin: 1.25rem 0 0;
  padding: 0;
}

.meta-row {
  display: flex;
  flex-direction: column;
  gap: 0.125rem;
  min-width: 0;
  padding-bottom: 0.75rem;
  border-bottom: 1px dashed color-mix(in srgb, var(--edge) 72%, transparent);
}

.meta-row:last-child {
  padding-bottom: 0;
  border-bottom: none;
}

.meta-row dt {
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.5;
}

.meta-row dd {
  margin: 0;
  color: var(--ink);
  font-size: 0.9375rem;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.mono {
  font-family: var(--mono);
  font-size: 0.875rem;
}

.numeric {
  font-variant-numeric: tabular-nums;
}

.side-hint {
  margin-top: 1rem;
  padding-top: 1rem;
  border-top: 1px solid color-mix(in srgb, var(--edge) 55%, transparent);
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.6;
}

.spin {
  animation: editor-spin 1s linear infinite;
}

@keyframes editor-spin {
  to {
    transform: rotate(360deg);
  }
}

@media (prefers-reduced-motion: reduce) {
  .spin {
    animation: none;
  }
}

:global(:root[data-motion='off']) .spin {
  animation: none;
}

@media (max-width: 47.99rem) {
  .editor-actions {
    align-items: stretch;
  }

  .editor-actions__links,
  .editor-actions__primary {
    width: 100%;
  }

  .editor-actions__links :deep(.el-button),
  .editor-actions__links .public-link,
  .editor-actions__primary :deep(.el-button) {
    flex: 1 1 auto;
  }
}
</style>
