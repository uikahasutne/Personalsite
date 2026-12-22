<script setup lang="ts">
import { ref } from 'vue'
import { useI18n } from '@/i18n'
import { useAuthStore } from '@/stores/auth'
import { folders, type Folder, listMedia, uploadMedia, type MediaPage } from '@/api/media'
import { apiRequest } from '@/api/http'

const props = defineProps<{ categoryId?: string }>()
const model = defineModel<string>({ required: true })
const { t } = useI18n()
const auth = useAuthStore()
const picker = ref<HTMLInputElement>()
const folder = ref<Folder | ''>('')
const library = ref<MediaPage>()
const busy = ref(false)
const failed = ref(false)

async function run(task: (token: string) => Promise<void>) {
  if (busy.value || !auth.token) return
  failed.value = false
  busy.value = true
  try {
    await task(auth.token)
  } catch {
    failed.value = true
  } finally {
    busy.value = false
  }
}

function browse(page: number) {
  return run(async token => {
    library.value = await listMedia({ page, size: 8, folder: folder.value }, token)
  })
}

function choose(source: string | File) {
  return run(async token => {
    const coverUrl = typeof source === 'string' ? source : (await uploadMedia(source, token, 'COVER')).url
    if (props.categoryId) {
      await apiRequest(`/api/v1/admin/categories/${props.categoryId}/cover`, {
        method: 'PUT', token, body: { coverUrl },
      })
    }
    model.value = coverUrl
    library.value = undefined
  })
}

function pick() {
  const file = picker.value?.files?.[0]
  if (file && picker.value) {
    picker.value.value = ''
    void choose(file)
  }
}
</script>
<template>
  <fieldset class="cover-field" :disabled="busy">
    <legend v-if="categoryId">{{ t('section.categoryCover') }}</legend>
    <img v-if="model" :src="model" alt="" class="preview" />
    <input ref="picker" hidden type="file" accept="image/jpeg,image/png" @change="pick" />
    <button type="button" @click="picker?.click()">{{ t('section.uploadCover') }}</button>
    <button type="button" @click="library ? library = undefined : browse(1)">
      {{ t(library ? 'section.closeMedia' : 'section.chooseCover') }}
    </button>
    <button v-if="model" type="button" @click="choose('')">{{ t('section.removeCover') }}</button>
    <p v-if="failed" role="alert">{{ t('section.coverError') }}</p>
    <div v-if="library">
      <select v-model="folder" :aria-label="t('folders.label')" @change="browse(1)">
        <option value="">{{ t('folders.all') }}</option>
        <option v-for="key in folders" :key="key" :value="key">{{ t(`folders.${key}`) }}</option>
      </select>
      <div class="media-grid">
        <button v-for="image in library.items" :key="image.id" type="button" :title="image.originalName" @click="choose(image.url)">
          <img :src="image.url" :alt="image.originalName" />
        </button>
      </div>
      <span v-if="!library.total">{{ t('section.emptyMedia') }}</span>
      <button v-if="library.page > 1" type="button" @click="browse(library.page-1)">{{ t('section.prevMedia') }}</button>
      <button v-if="library.page * library.size < library.total" type="button" @click="browse(library.page+1)">{{ t('section.nextMedia') }}</button>
    </div>
  </fieldset>
</template>
<style scoped>
.cover-field {min-width:0;width:100%;padding:0;border:0;margin:6px 0;font-size:14px}
legend {color:var(--muted);font-size:13px}
button {color:var(--el-color-primary);cursor:pointer;padding:6px 0;margin-right:16px;background:none;border:none;font:inherit}
button:hover {text-decoration:underline}
img {display:block;object-fit:cover;border-radius:6px;width:100%;aspect-ratio:16/9}
.preview {width:min(180px,100%);margin:6px 0}
.media-grid {display:grid;grid-template-columns:repeat(auto-fit,minmax(100px,1fr));gap:8px;max-width:640px}
.media-grid button {padding:0;margin:0;max-width:185px}
.media-grid button:hover {outline:2px solid var(--el-color-primary)}
[role=alert] {color:var(--el-color-danger)}
</style>
