<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import {
  CircleCheck,
  Delete,
  EditPen,
  FolderOpened,
  Loading,
  Plus,
  PriceTag,
  Refresh,
  Search,
} from '@element-plus/icons-vue'

import {
  MAX_TERM_NAME_CHARS,
  MAX_TERM_QUERY_CHARS,
  charCount,
  createAdminTerm,
  deleteAdminTerm,
  listAdminTerms,
  normalizeTermName,
  termNameIssue,
  updateAdminTerm,
  type CountedTerm,
  type TermKind,
  type TermPage,
} from '@/api/taxonomy'
import ErrorNotice from '@/components/common/ErrorNotice.vue'
import ActionConfirmDialog from '@/components/taxonomy/ActionConfirmDialog.vue'
import { classifyTaxonomyError, type TaxonomyErrorKind } from '@/components/taxonomy/errors'
import { useI18n } from '@/i18n'
import { useTaxonomyI18n } from '@/i18n/taxonomy'
import CoverField from '@/components/editor/CoverField.vue'
import { useAuthStore } from '@/stores/auth'

interface FailureInfo {
  kind: TaxonomyErrorKind
  code: string
  requestId: string | null
}

interface RenameState {
  id: string
  originalName: string
  value: string
  saving: boolean
  validation: 'empty' | 'tooLong' | null
  failure: FailureInfo | null
}

const PAGE_SIZE = 10

const { t } = useI18n()
const { tt } = useTaxonomyI18n()
const auth = useAuthStore()

const headingRef = ref<HTMLElement | null>(null)
const section = ref<'ARTICLE'|'NOTE'>('ARTICLE')
const kind = ref<TermKind>('categories')

const loading = ref(false)
const loadedOnce = ref(false)
const loadError = ref<unknown>(null)
const pageData = ref<TermPage | null>(null)
const page = ref(1)
const appliedQ = ref('')
const filterForm = reactive<{ q: string }>({ q: '' })
let requestSeq = 0
let loadSeq = 0
let renameSeq = 0

const newName = ref('')
const creating = ref(false)
const createValidation = ref<'empty' | 'tooLong' | null>(null)
const createFailure = ref<FailureInfo | null>(null)
let createSeq = 0

const renaming = ref<RenameState | null>(null)

const pendingDelete = ref<CountedTerm | null>(null)
const deleting = ref(false)
const deleteFailure = ref<FailureInfo | null>(null)

const successMessage = ref('')
const focusedId = ref<string | null>(null)

const items = computed(() => pageData.value?.items ?? [])
const total = computed(() => pageData.value?.total ?? 0)
const pageSize = computed(() => pageData.value?.size ?? PAGE_SIZE)
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))
const pageOutOfRange = computed(
  () => loadedOnce.value && page.value > 1 && page.value > totalPages.value,
)
const hasActiveFilter = computed(() => appliedQ.value !== '')
const hasFilterInput = computed(() => filterForm.q.trim() !== '' || hasActiveFilter.value)

const kindLabel = computed(() =>
  tt(kind.value === 'categories' ? 'taxonomy.kind.categories' : 'taxonomy.kind.tags'),
)
const kindWord = computed(() =>
  tt(kind.value === 'categories' ? 'taxonomy.kindWord.categories' : 'taxonomy.kindWord.tags'),
)

const pageNumbers = computed<number[]>(() => {
  const pages = totalPages.value
  if (pages <= 7) return Array.from({ length: pages }, (_, index) => index + 1)
  const current = Math.min(page.value, pages)
  const start = Math.max(1, Math.min(current - 2, pages - 4))
  const numbers: number[] = []
  for (let offset = 0; offset < 5; offset += 1) numbers.push(start + offset)
  return numbers
})

function failureFrom(error: unknown): FailureInfo {
  const api = error as { code?: unknown; requestId?: unknown } | null
  return {
    kind: classifyTaxonomyError(error),
    code: typeof api?.code === 'string' ? api.code : 'UNKNOWN',
    requestId: typeof api?.requestId === 'string' ? api.requestId : null,
  }
}

function failureText(failure: FailureInfo, termName = ''): string {
  const params = { kind: kindWord.value, name: termName, count: 0 }
  switch (failure.kind) {
    case 'conflict':
      return tt('taxonomy.error.conflict', params)
    case 'inUse':
      return tt('taxonomy.error.inUse', params)
    case 'notFound':
      return tt('taxonomy.error.notFound', params)
    case 'validation':
      return tt('taxonomy.error.validation', params)
    case 'network':
      return tt('taxonomy.error.network', params)
    case 'timeout':
      return tt('taxonomy.error.timeout', params)
    case 'server':
      return tt('taxonomy.error.server', params)
    case 'unauthorized':
      return tt('taxonomy.error.unauthorized', params)
    default:
      return tt('taxonomy.error.unknown', params)
  }
}

const createErrorMessage = computed(() => {
  if (createValidation.value === 'empty') return tt('taxonomy.validation.empty', { kind: kindLabel.value })
  if (createValidation.value === 'tooLong') {
    return tt('taxonomy.validation.tooLong', {
      kind: kindLabel.value,
      count: charCount(normalizeTermName(newName.value)),
    })
  }
  if (createFailure.value) return failureText(createFailure.value)
  return null
})

const renameErrorMessage = computed(() => {
  const state = renaming.value
  if (!state) return null
  if (state.validation === 'empty') return tt('taxonomy.validation.empty', { kind: kindLabel.value })
  if (state.validation === 'tooLong') {
    return tt('taxonomy.validation.tooLong', {
      kind: kindLabel.value,
      count: charCount(normalizeTermName(state.value)),
    })
  }
  if (state.failure) return failureText(state.failure, state.originalName)
  return null
})

const deleteErrorMessage = computed(() => {
  const term = pendingDelete.value
  const failure = deleteFailure.value
  if (!term || !failure) return null
  if (failure.kind === 'inUse') {
    return tt('taxonomy.error.inUse', {
      kind: kindWord.value,
      name: term.name,
      count: term.articleCount,
    })
  }
  return failureText(failure, term.name)
})

const deleteErrorMeta = computed(() => {
  const failure = deleteFailure.value
  if (!failure) return null
  return { code: failure.code, requestId: failure.requestId }
})

const renameFieldId = (id: string): string => `taxonomy-rename-${kind.value}-${id}`

function clearFeedback(): void {
  successMessage.value = ''
}

async function loadTerms(): Promise<void> {
  const token = auth.token
  if (!token) return
  const currentKind = kind.value
  const seq = ++requestSeq
  loading.value = true
  loadError.value = null
  try {
    const result = await listAdminTerms(
      currentKind,
      { page: page.value, size: PAGE_SIZE, contentType: section.value, q: appliedQ.value || undefined },
      token,
    )
    if (seq !== requestSeq || currentKind !== kind.value) return
    pageData.value = result
    loadedOnce.value = true
  } catch (error) {
    if (seq !== requestSeq || currentKind !== kind.value) return
    if (classifyTaxonomyError(error) === 'unauthorized') return
    loadError.value = error
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

/**
 * Reloads after a mutation. When the last item of a page beyond the first is removed, step back one
 * page so the user never lands on an empty out-of-range page.
 */
async function reloadAfterMutation(removedFromPage = false): Promise<void> {
  if (removedFromPage && items.value.length === 1 && page.value > 1) {
    page.value -= 1
  }
  await loadTerms()
}

function selectKind(next: TermKind, reload=false): void {
  if (!reload && next === kind.value) return
  kind.value = next
  page.value = 1
  appliedQ.value = ''
  filterForm.q = ''
  pageData.value = null
  loadedOnce.value = false
  loadError.value = null
  renaming.value = null
  createValidation.value = null
  createFailure.value = null
  deleteFailure.value = null
  clearFeedback()
  void loadTerms()
}

function submitCreate(): void {
  const token = auth.token
  if (!token || creating.value) return
  clearFeedback()
  const issue = termNameIssue(newName.value)
  if (issue) {
    createValidation.value = issue
    createFailure.value = null
    return
  }
  createValidation.value = null
  createFailure.value = null
  const seq = ++createSeq
  const currentKind = kind.value
  creating.value = true
  const name = normalizeTermName(newName.value)
  void createAdminTerm(currentKind, name, token, {}, section.value)
    .then(async (created: CountedTerm) => {
      if (seq !== createSeq || currentKind !== kind.value) return
      successMessage.value = tt('taxonomy.create.success', { kind: kindLabel.value, name: created.name })
      newName.value = ''
      createValidation.value = null
      await loadTerms()
    })
    .catch(async (error: unknown) => {
      if (seq !== createSeq || currentKind !== kind.value) return
      const failure = failureFrom(error)
      if (failure.kind === 'unauthorized') return
      createFailure.value = failure
    })
    .finally(() => {
      if (seq === createSeq) creating.value = false
    })
}

function handleCreateInput(): void {
  if (createValidation.value) createValidation.value = null
  if (createFailure.value) createFailure.value = null
}

function startRename(term: CountedTerm): void {
  if (deleting.value) return
  clearFeedback()
  renameSeq += 1
  renaming.value = {
    id: term.id,
    originalName: term.name,
    value: term.name,
    saving: false,
    validation: null,
    failure: null,
  }
  focusRenameInput(term.id)
}

function focusRenameInput(id: string): void {
  void nextTick(() => {
    const input = document.getElementById(renameFieldId(id)) as HTMLInputElement | null
    input?.focus()
    input?.select()
  })
}

function cancelRename(): void {
  if (renaming.value?.saving) return
  renameSeq += 1
  renaming.value = null
}

function handleRenameInput(): void {
  const state = renaming.value
  if (!state) return
  if (state.validation) state.validation = null
  if (state.failure) state.failure = null
}

function submitRename(): void {
  const state = renaming.value
  const token = auth.token
  if (!state || !token || state.saving) return
  clearFeedback()
  const issue = termNameIssue(state.value)
  if (issue) {
    state.validation = issue
    state.failure = null
    focusRenameInput(state.id)
    return
  }
  const name = normalizeTermName(state.value)
  if (name === state.originalName) {
    renaming.value = null
    return
  }
  state.validation = null
  state.failure = null
  state.saving = true
  const seq = ++renameSeq
  const currentKind = kind.value
  const termId = state.id
  const oldName = state.originalName
  void updateAdminTerm(currentKind, termId, name, token)
    .then(async (updated: CountedTerm) => {
      if (seq !== renameSeq || currentKind !== kind.value) return
      renaming.value = null
      focusedId.value = termId
      successMessage.value = tt('taxonomy.rename.success', {
        kind: kindLabel.value,
        oldName,
        newName: updated.name,
      })
      await loadTerms()
      focusRowAction(termId)
    })
    .catch(async (error: unknown) => {
      if (seq !== renameSeq || currentKind !== kind.value) return
      if (renaming.value?.id !== termId) return
      const failure = failureFrom(error)
      if (failure.kind === 'unauthorized') return
      renaming.value.saving = false
      renaming.value.failure = failure
    })
}

function focusRowAction(id: string): void {
  void nextTick(() => {
    const button = document.getElementById(`taxonomy-rename-btn-${kind.value}-${id}`)
    button?.focus()
  })
}

function requestDelete(term: CountedTerm): void {
  if (deleting.value) return
  clearFeedback()
  deleteFailure.value = null
  pendingDelete.value = term
}

function closeDeleteDialog(): void {
  if (deleting.value) return
  deleteFailure.value = null
  pendingDelete.value = null
}

async function performDelete(): Promise<void> {
  const term = pendingDelete.value
  const token = auth.token
  if (!term || !token || deleting.value) return
  deleting.value = true
  deleteFailure.value = null
  const currentKind = kind.value
  const seq = ++loadSeq
  try {
    await deleteAdminTerm(currentKind, term.id, token)
    if (seq !== loadSeq || currentKind !== kind.value) return
    deleting.value = false
    pendingDelete.value = null
    successMessage.value = tt('taxonomy.delete.success', { kind: kindLabel.value, name: term.name })
    await reloadAfterMutation(true)
  } catch (error) {
    if (seq !== loadSeq || currentKind !== kind.value) return
    const failure = failureFrom(error)
    if (failure.kind === 'unauthorized') {
      deleting.value = false
      return
    }
    deleting.value = false
    deleteFailure.value = failure
  }
}

function submitFilters(): void {
  if (loading.value) return
  clearFeedback()
  page.value = 1
  appliedQ.value = filterForm.q.trim().slice(0, MAX_TERM_QUERY_CHARS)
  renaming.value = null
  void loadTerms()
}

function handleKeywordClear(): void {
  filterForm.q = ''
  submitFilters()
}

function resetFilters(): void {
  filterForm.q = ''
  page.value = 1
  appliedQ.value = ''
  renaming.value = null
  void loadTerms()
}

function changePage(target: number): void {
  if (loading.value || target < 1 || target > totalPages.value || target === page.value) return
  window.scrollTo({ top: 0 })
  page.value = target
  renaming.value = null
  void loadTerms()
}

const deleteDialogVisible = computed({
  get: () => pendingDelete.value !== null,
  set: (value: boolean) => {
    if (!value) closeDeleteDialog()
  },
})

onMounted(() => {
  void nextTick(() => {
    headingRef.value?.focus({ preventScroll: true })
  })
  void loadTerms()
})
</script>

<template>
  <div class="taxonomy-page">
    <header class="page-head">
      <p class="page-eyebrow">{{ tt('taxonomy.eyebrow') }}</p>
      <h1 ref="headingRef" class="page-title" tabindex="-1">{{ tt('taxonomy.title') }}</h1>
      <p class="page-subtitle">{{ tt('taxonomy.subtitle') }}</p>
    </header>

    <el-radio-group v-if="kind==='categories'" v-model="section" :disabled="creating || !!renaming || !!pendingDelete" :aria-label="t('section.label')" @change="selectKind('categories',true)">
      <el-radio-button value="ARTICLE">{{ t('section.article') }}</el-radio-button>
      <el-radio-button value="NOTE">{{ t('section.note') }}</el-radio-button>
    </el-radio-group>
    <div class="kind-tabs" role="tablist" :aria-label="tt('taxonomy.tabs.label')">
      <button
        type="button"
        role="tab"
        class="kind-tab"
        :class="{ 'is-active': kind === 'categories' }"
        :aria-selected="kind === 'categories'"
        :tabindex="kind === 'categories' ? 0 : -1"
        @click="selectKind('categories')"
      >
        <el-icon aria-hidden="true">
          <FolderOpened />
        </el-icon>
        <span>{{ tt('taxonomy.kind.categories') }}</span>
      </button>
      <button
        type="button"
        role="tab"
        class="kind-tab"
        :class="{ 'is-active': kind === 'tags' }"
        :aria-selected="kind === 'tags'"
        :tabindex="kind === 'tags' ? 0 : -1"
        @click="selectKind('tags')"
      >
        <el-icon aria-hidden="true">
          <PriceTag />
        </el-icon>
        <span>{{ tt('taxonomy.kind.tags') }}</span>
      </button>
    </div>

    <el-card class="glass-card create-card" shadow="never">
      <section class="create-section" :aria-labelledby="`taxonomy-create-title-${kind}`">
        <div class="section-head">
          <h2 :id="`taxonomy-create-title-${kind}`" class="section-title">
            {{ tt('taxonomy.create.title', { kind: kindLabel }) }}
          </h2>
          <p class="section-hint">{{ tt('taxonomy.create.hint', { kind: kindLabel }) }}</p>
        </div>

        <form class="create-form" novalidate @submit.prevent="submitCreate">
          <div class="create-field">
            <label class="field-label" :for="`taxonomy-create-name-${kind}`">
              {{ tt('taxonomy.create.label', { kind: kindLabel }) }}
            </label>
            <el-input
              :id="`taxonomy-create-name-${kind}`"
              v-model="newName"
              name="name"
              size="large"
              :maxlength="MAX_TERM_NAME_CHARS * 2"
              autocomplete="off"
              :disabled="creating"
              :aria-invalid="createErrorMessage ? 'true' : undefined"
              aria-describedby="taxonomy-create-feedback"
              :placeholder="tt('taxonomy.create.placeholder', { kind: kindLabel })"
              @input="handleCreateInput"
            />
          </div>
          <el-button
            type="primary"
            native-type="submit"
            class="create-button"
            :loading="creating"
            :disabled="creating"
            :aria-busy="creating"
          >
            <el-icon v-if="!creating" aria-hidden="true">
              <Plus />
            </el-icon>
            <span>{{
              creating ? tt('taxonomy.create.submitting', { kind: kindLabel }) : tt('taxonomy.create.submit', { kind: kindLabel })
            }}</span>
          </el-button>
        </form>

        <div id="taxonomy-create-feedback" class="create-feedback" aria-live="polite">
          <div v-if="createErrorMessage" class="inline-error" role="alert">
            <p class="inline-error__text">{{ createErrorMessage }}</p>
            <dl v-if="createFailure && (createFailure.code || createFailure.requestId)" class="inline-error__meta">
              <div v-if="createFailure.requestId">
                <dt>{{ t('common.requestId') }}</dt>
                <dd>{{ createFailure.requestId }}</dd>
              </div>
              <div v-if="createFailure.code">
                <dt>{{ t('common.errorCode') }}</dt>
                <dd>{{ createFailure.code }}</dd>
              </div>
            </dl>
            <div v-if="createFailure" class="inline-error__actions">
              <el-button
                size="small"
                class="retry-button"
                :loading="creating"
                :disabled="creating"
                @click="submitCreate"
              >
                {{ tt('taxonomy.error.retry') }}
              </el-button>
            </div>
          </div>
        </div>
      </section>
    </el-card>

    <el-card class="glass-card filter-card" shadow="never">
      <form
        class="filter-form"
        role="search"
        :aria-label="tt('taxonomy.search.label', { kind: kindLabel })"
        @submit.prevent="submitFilters"
      >
        <div class="filter-field">
          <label class="field-label" :for="`taxonomy-filter-q-${kind}`">
            {{ tt('taxonomy.search.label', { kind: kindLabel }) }}
          </label>
          <el-input
            :id="`taxonomy-filter-q-${kind}`"
            v-model="filterForm.q"
            class="filter-control"
            name="q"
            size="large"
            :maxlength="MAX_TERM_QUERY_CHARS"
            clearable
            autocomplete="off"
            :prefix-icon="Search"
            :aria-label="tt('taxonomy.search.inputLabel', { kind: kindLabel })"
            :placeholder="tt('taxonomy.search.placeholder', { kind: kindLabel })"
            @keydown.enter.prevent="submitFilters"
            @clear="handleKeywordClear"
          />
        </div>
        <div class="filter-actions">
          <el-button type="primary" native-type="submit" class="filter-action" :disabled="loading">
            <el-icon aria-hidden="true">
              <Search />
            </el-icon>
            <span>{{ tt('taxonomy.search.submit') }}</span>
          </el-button>
          <el-button class="filter-action" :disabled="!hasFilterInput || loading" @click="resetFilters">
            <el-icon aria-hidden="true">
              <Refresh />
            </el-icon>
            <span>{{ tt('taxonomy.search.reset') }}</span>
          </el-button>
        </div>
      </form>
    </el-card>

    <ErrorNotice
      v-if="loadError"
      variant="panel"
      :error="loadError"
      :title="tt('taxonomy.list.error.title', { kind: kindLabel })"
      :description="tt('taxonomy.list.error.description', { kind: kindLabel })"
      show-retry
      :retrying="loading"
      :retry-label="t('common.retry')"
      @retry="loadTerms"
    />

    <div
      v-else-if="!loadedOnce && loading"
      class="state-panel glass-surface"
      role="status"
      aria-live="polite"
    >
      <el-icon class="spin" :size="22" aria-hidden="true">
        <Loading />
      </el-icon>
      <p class="state-title">{{ tt('taxonomy.list.loading', { kind: kindLabel }) }}</p>
    </div>

    <template v-else-if="pageData">
      <div class="list-summary">
        <p class="list-count" role="status" aria-live="polite">
          {{ tt('taxonomy.list.summary', { kind: kindLabel, total }) }}
        </p>
        <p v-if="loading" class="list-refreshing" role="status" aria-live="polite">
          <el-icon class="spin" :size="16" aria-hidden="true">
            <Loading />
          </el-icon>
          <span>{{ tt('taxonomy.list.refreshing') }}</span>
        </p>
      </div>

      <p v-if="successMessage" class="status-banner status-banner--success" role="status">
        <el-icon :size="18" aria-hidden="true">
          <CircleCheck />
        </el-icon>
        <span>{{ successMessage }}</span>
      </p>

      <div v-if="items.length === 0" class="state-panel glass-surface" role="status">
        <template v-if="pageOutOfRange">
          <h2 class="state-title">{{ tt('taxonomy.list.outOfRange.title', { kind: kindLabel }) }}</h2>
          <p class="state-description">
            {{ tt('taxonomy.list.outOfRange.description', { kind: kindLabel }) }}
          </p>
          <el-button type="primary" class="state-action" @click="changePage(1)">
            {{ tt('taxonomy.list.outOfRange.action') }}
          </el-button>
        </template>
        <template v-else-if="hasActiveFilter">
          <h2 class="state-title">
            {{ tt('taxonomy.list.emptyFiltered.title', { kind: kindLabel }) }}
          </h2>
          <p class="state-description">
            {{ tt('taxonomy.list.emptyFiltered.description', { kind: kindLabel }) }}
          </p>
          <el-button type="primary" class="state-action" @click="resetFilters">
            {{ tt('taxonomy.list.emptyFiltered.action') }}
          </el-button>
        </template>
        <template v-else>
          <h2 class="state-title">{{ tt('taxonomy.list.empty.title', { kind: kindLabel }) }}</h2>
          <p class="state-description">
            {{ tt('taxonomy.list.empty.description', { kind: kindLabel }) }}
          </p>
        </template>
      </div>

      <template v-else>
        <ul
          class="term-list"
          :class="{ 'is-refreshing': loading }"
          :aria-label="tt('taxonomy.list.label', { kind: kindLabel })"
          :aria-busy="loading"
        >
          <li
            v-for="term in items"
            :key="`${kind}-${term.id}`"
            class="term-item glass-surface"
            :class="{ 'is-focused': focusedId === term.id }"
          >
            <template v-if="renaming && renaming.id === term.id">
              <form class="rename-form" novalidate @submit.prevent="submitRename">
                <div class="rename-field">
                  <label class="field-label" :for="renameFieldId(term.id)">
                    {{ tt('taxonomy.rename.label', { kind: kindLabel }) }}
                  </label>
                  <el-input
                    :id="renameFieldId(term.id)"
                    v-model="renaming.value"
                    size="large"
                    :maxlength="MAX_TERM_NAME_CHARS * 2"
                    autocomplete="off"
                    :disabled="renaming.saving"
                    :aria-invalid="renameErrorMessage ? 'true' : undefined"
                    aria-describedby="taxonomy-rename-feedback"
                    @input="handleRenameInput"
                    @keydown.esc.prevent="cancelRename"
                  />
                </div>
                <div class="term-item__actions">
                  <el-button
                    type="primary"
                    native-type="submit"
                    class="item-action"
                    :loading="renaming.saving"
                    :disabled="renaming.saving"
                    :aria-busy="renaming.saving"
                  >
                    <span>{{
                      renaming.saving
                        ? tt('taxonomy.rename.saving')
                        : tt('taxonomy.rename.save')
                    }}</span>
                  </el-button>
                  <el-button class="item-action" :disabled="renaming.saving" @click="cancelRename">
                    {{ tt('taxonomy.rename.cancel') }}
                  </el-button>
                </div>
              </form>
              <div
                v-if="renameErrorMessage"
                id="taxonomy-rename-feedback"
                class="inline-error inline-error--compact"
                role="alert"
              >
                <p class="inline-error__text">{{ renameErrorMessage }}</p>
                <dl
                  v-if="renaming.failure && (renaming.failure.code || renaming.failure.requestId)"
                  class="inline-error__meta"
                >
                  <div v-if="renaming.failure.requestId">
                    <dt>{{ t('common.requestId') }}</dt>
                    <dd>{{ renaming.failure.requestId }}</dd>
                  </div>
                  <div v-if="renaming.failure.code">
                    <dt>{{ t('common.errorCode') }}</dt>
                    <dd>{{ renaming.failure.code }}</dd>
                  </div>
                </dl>
              </div>
            </template>

            <template v-else>
              <div class="term-item__main">
                <h2 class="term-item__name">{{ term.name }}</h2>
                <dl class="term-meta">
                  <dt>{{ tt('taxonomy.list.count') }}</dt>
                  <dd class="numeric">
                    {{
                      term.articleCount > 0
                        ? tt('taxonomy.list.countValue', { count: term.articleCount })
                        : tt('taxonomy.list.countNone')
                    }}
                  </dd>
                </dl>
                <CoverField v-if="kind === 'categories'" v-model="term.coverUrl" :category-id="term.id" />
              </div>
              <div class="term-item__actions">
                <el-button
                  :id="`taxonomy-rename-btn-${kind}-${term.id}`"
                  type="primary"
                  plain
                  class="item-action"
                  :disabled="deleting"
                  :aria-label="tt('taxonomy.item.renameAria', { kind: kindLabel, name: term.name })"
                  @click="startRename(term)"
                >
                  <el-icon aria-hidden="true">
                    <EditPen />
                  </el-icon>
                  <span>{{ tt('taxonomy.item.rename') }}</span>
                </el-button>
                <el-button
                  type="danger"
                  plain
                  class="item-action"
                  :disabled="deleting"
                  :aria-label="tt('taxonomy.item.deleteAria', { kind: kindLabel, name: term.name })"
                  @click="requestDelete(term)"
                >
                  <el-icon aria-hidden="true">
                    <Delete />
                  </el-icon>
                  <span>{{ tt('taxonomy.item.delete') }}</span>
                </el-button>
              </div>
            </template>
          </li>
        </ul>

        <nav
          v-if="total > 0 && !pageOutOfRange"
          class="pagination"
          :aria-label="tt('taxonomy.pagination.label', { kind: kindLabel })"
        >
          <div class="pagination__pager">
            <el-button
              class="page-button"
              :disabled="loading || page <= 1"
              @click="changePage(page - 1)"
            >
              {{ tt('taxonomy.pagination.previous') }}
            </el-button>
            <el-button
              v-for="number in pageNumbers"
              :key="number"
              class="page-button page-number"
              :class="{ 'is-current': number === page }"
              :aria-current="number === page ? 'page' : undefined"
              :aria-label="tt('taxonomy.pagination.pageInfo', { page: number, pages: totalPages })"
              :disabled="loading"
              @click="changePage(number)"
            >
              {{ number }}
            </el-button>
            <el-button
              class="page-button"
              :disabled="loading || page >= totalPages"
              @click="changePage(page + 1)"
            >
              {{ tt('taxonomy.pagination.next') }}
            </el-button>
          </div>
          <p class="pagination__info">
            {{ tt('taxonomy.pagination.pageInfo', { page, pages: totalPages }) }}
          </p>
        </nav>
      </template>
    </template>

    <ActionConfirmDialog
      v-model="deleteDialogVisible"
      :title="tt('taxonomy.delete.title', { kind: kindLabel })"
      :message="
        tt('taxonomy.delete.message', {
          kind: kindLabel,
          name: pendingDelete?.name ?? '',
        })
      "
      :hint="tt('taxonomy.delete.hint', { kind: kindLabel })"
      :confirm-text="
        deleting
          ? tt('taxonomy.delete.deleting')
          : tt('taxonomy.delete.confirm')
      "
      :cancel-text="tt('taxonomy.delete.cancel')"
      tone="danger"
      :loading="deleting"
      :error-text="deleteErrorMessage"
      :error-meta="deleteErrorMeta"
      :meta-labels="{ requestId: t('common.requestId'), errorCode: t('common.errorCode') }"
      @confirm="performDelete"
    >
      <div v-if="pendingDelete" class="delete-object">
        <p class="delete-object__label">
          {{ tt('taxonomy.delete.objectLabel', { kind: kindLabel }) }}
        </p>
        <p class="delete-object__name">{{ pendingDelete.name }}</p>
        <p class="delete-object__count">
          {{
            tt('taxonomy.delete.objectCount', {
              kind: kindLabel,
              count: pendingDelete.articleCount,
            })
          }}
        </p>
      </div>
    </ActionConfirmDialog>
  </div>
</template>

<style scoped>
.taxonomy-page {
  display: flex;
  flex-direction: column;
  gap: clamp(1rem, 2.5vw, 1.5rem);
}

.page-head {
  display: flex;
  flex-direction: column;
  gap: 0.45rem;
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

.kind-tabs {
  display: inline-flex;
  flex-wrap: wrap;
  align-self: flex-start;
  gap: 0.25rem;
  padding: 0.25rem;
  border: 1px solid color-mix(in srgb, var(--edge) 80%, transparent);
  border-radius: 999px;
  background-color: var(--glass);
  box-shadow: var(--shadow);
}

.kind-tab {
  display: inline-flex;
  align-items: center;
  gap: 0.4rem;
  min-height: 2.75rem;
  padding: 0 1.125rem;
  border: 0;
  border-radius: 999px;
  background-color: transparent;
  color: var(--muted);
  font-size: 0.9375rem;
  font-weight: 500;
  cursor: pointer;
  transition:
    color var(--duration) ease,
    background-color var(--duration) ease;
}

.kind-tab:hover {
  background-color: color-mix(in srgb, var(--accent) 10%, transparent);
  color: var(--accent);
}

.kind-tab.is-active {
  background-color: var(--accent);
  color: var(--on-accent);
  font-weight: 600;
}

.kind-tab:focus-visible {
  outline: 3px solid var(--accent);
  outline-offset: 2px;
}

.create-section {
  display: flex;
  flex-direction: column;
  gap: 0.875rem;
  min-width: 0;
}

.section-head {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
}

.section-title {
  font-size: 1.25rem;
  line-height: 1.35;
}

.section-hint {
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.65;
}

.field-label {
  display: block;
  color: var(--ink);
  font-size: 0.875rem;
  font-weight: 600;
  line-height: 1.4;
}

.create-form {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 0.75rem 1rem;
}

.create-field {
  display: flex;
  flex: 1 1 18rem;
  flex-direction: column;
  gap: 0.375rem;
  min-width: 0;
}

.create-button,
.filter-action,
.state-action,
.page-button,
.retry-button {
  min-height: 2.75rem;
  margin-left: 0;
  padding: 0 1.125rem;
  border-radius: 999px;
}

.create-button :deep(.el-icon),
.filter-action :deep(.el-icon),
.state-action :deep(.el-icon),
.item-action :deep(.el-icon) {
  margin-right: 0.35rem;
}

.create-feedback:empty {
  display: none;
}

.inline-error {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  padding: 0.75rem 0.875rem;
  border: 1px solid color-mix(in srgb, var(--danger) 35%, transparent);
  border-radius: 0.875rem;
  background-color: color-mix(in srgb, var(--danger) 8%, var(--paper));
}

.inline-error--compact {
  margin-top: 0.5rem;
}

.inline-error__text {
  color: var(--danger);
  font-size: 0.875rem;
  font-weight: 600;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.inline-error__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 0.25rem 1.25rem;
  margin: 0;
  color: var(--muted);
  font-size: 0.8125rem;
}

.inline-error__meta div {
  display: flex;
  gap: 0.375rem;
  min-width: 0;
}

.inline-error__meta dt {
  flex: none;
}

.inline-error__meta dd {
  margin: 0;
  color: var(--ink);
  font-family: var(--mono);
  overflow-wrap: anywhere;
}

.inline-error__actions {
  margin-top: 0.25rem;
}

.filter-form {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 0.875rem 1rem;
}

.filter-field {
  display: flex;
  flex: 1 1 18rem;
  flex-direction: column;
  gap: 0.375rem;
  min-width: 0;
}

.filter-control {
  width: 100%;
}

.filter-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
}

.filter-actions :deep(.el-button) {
  margin-left: 0;
}

.list-summary {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 0.25rem 1rem;
  min-height: 1.75rem;
}

.list-count,
.list-refreshing {
  color: var(--muted);
  font-size: 0.9375rem;
  line-height: 1.5;
}

.list-refreshing {
  display: inline-flex;
  align-items: center;
  gap: 0.375rem;
}

.status-banner {
  display: flex;
  align-items: flex-start;
  gap: 0.5rem;
  padding: 0.75rem 1rem;
  border-radius: 0.875rem;
  color: var(--ink);
  font-size: 0.9375rem;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.status-banner--success {
  border: 1px solid color-mix(in srgb, var(--accent) 35%, transparent);
  background-color: color-mix(in srgb, var(--accent) 10%, var(--paper));
}

.status-banner .el-icon {
  flex: none;
  margin-top: 0.15rem;
  color: var(--accent);
}

.state-panel {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 0.625rem;
  padding: clamp(1.75rem, 5vw, 3rem) clamp(1.25rem, 4vw, 2rem);
  text-align: center;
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

.state-action {
  margin-top: 0.25rem;
}

.term-list {
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
  margin: 0;
  padding: 0;
  list-style: none;
  transition: opacity var(--duration) ease;
}

.term-list.is-refreshing {
  opacity: 0.65;
}

.term-item {
  display: flex;
  flex-direction: column;
  gap: 0.75rem 1rem;
  padding: 0.875rem 1rem;
  transition: border-color var(--duration) ease;
}

.term-item:focus-within,
.term-item.is-focused {
  border-color: color-mix(in srgb, var(--accent) 45%, var(--edge));
}

.term-item__main {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 0.25rem;
  min-width: 0;
}

.term-item__name {
  font-family: var(--title);
  font-size: 1.125rem;
  font-weight: 600;
  line-height: 1.45;
  overflow-wrap: anywhere;
}

.term-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 0.25rem 0.5rem;
  margin: 0;
}

.term-meta dt {
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.5;
}

.term-meta dd {
  margin: 0;
  color: var(--ink);
  font-size: 0.875rem;
  line-height: 1.5;
}

.numeric {
  font-variant-numeric: tabular-nums;
}

.term-item__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
}

.item-action {
  min-height: 2.75rem;
  margin-left: 0;
  padding: 0 1rem;
  border-radius: 999px;
}

.rename-form {
  display: flex;
  flex: 1;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 0.5rem 0.75rem;
  min-width: 0;
}

.rename-field {
  display: flex;
  flex: 1 1 14rem;
  flex-direction: column;
  gap: 0.375rem;
  min-width: 0;
}

.rename-field :deep(.el-input) {
  width: 100%;
}

@media (min-width: 48rem) {
  .term-item {
    flex-direction: row;
    align-items: center;
    justify-content: space-between;
    padding: 1rem 1.25rem;
  }

  .term-item__actions {
    flex: none;
  }
}

.pagination {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem 1rem;
}

.pagination__pager {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.375rem;
}

.pagination__pager :deep(.el-button) {
  margin-left: 0;
}

.page-number {
  min-width: 2.75rem;
  padding: 0 0.5rem;
}

.page-number.is-current {
  --el-button-text-color: var(--on-accent);
  --el-button-bg-color: var(--accent);
  --el-button-border-color: var(--accent);
  --el-button-hover-text-color: var(--on-accent);
  --el-button-hover-bg-color: color-mix(in srgb, var(--accent) 88%, var(--ink));
  --el-button-hover-border-color: color-mix(in srgb, var(--accent) 88%, var(--ink));
  font-weight: 600;
}

.pagination__info {
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.5;
}

.spin {
  animation: taxonomy-spin 1s linear infinite;
}

@keyframes taxonomy-spin {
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

.delete-object {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  padding: 0.75rem 0.875rem;
  border: 1px solid color-mix(in srgb, var(--edge) 80%, transparent);
  border-radius: 0.875rem;
  background-color: color-mix(in srgb, var(--ink) 4%, var(--paper));
}

.delete-object__label {
  color: var(--muted);
  font-size: 0.8125rem;
  line-height: 1.5;
}

.delete-object__name {
  color: var(--ink);
  font-family: var(--title);
  font-size: 1.0625rem;
  font-weight: 600;
  line-height: 1.45;
  overflow-wrap: anywhere;
}

.delete-object__count {
  color: var(--muted);
  font-size: 0.8125rem;
  line-height: 1.5;
  font-variant-numeric: tabular-nums;
}

@media (max-width: 47.99rem) {
  .kind-tabs {
    align-self: stretch;
  }

  .kind-tab {
    flex: 1 1 0;
    justify-content: center;
  }

  .create-form,
  .filter-form {
    align-items: stretch;
  }

  .create-field,
  .filter-field {
    flex-basis: 100%;
  }

  .create-button,
  .filter-actions {
    width: 100%;
  }

  .create-button,
  .filter-actions :deep(.el-button) {
    flex: 1 1 auto;
  }

  .term-item__actions :deep(.el-button) {
    flex: 1 1 auto;
  }
}
</style>
