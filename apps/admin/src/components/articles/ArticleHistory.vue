<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElDialog, ElRadioButton, ElRadioGroup, vLoading } from 'element-plus'
import { useRouter } from 'vue-router'
import { apiRequest } from '@/api/http'
import { createAdminArticle, type ArticleEditInput } from '@/api/articles'
import { useI18n } from '@/i18n'
import { useAuthStore } from '@/stores/auth'

const { locale } = useI18n()
const labels = computed(() => ({
  'zh-CN': ['历史与回收站','编辑历史','回收站','恢复为私密副本','加载更早记录','暂无记录','操作失败，请检查登录状态及原图片是否存在。','原稿不会被覆盖，副本使用新链接。'],
  'en-US': ['History and trash','Revisions','Trash','Restore private copy','Load older','No records','Check your session and original images.','The original is preserved. The copy gets a new URL.'],
  'ja-JP': ['履歴とごみ箱','編集履歴','ごみ箱','非公開のコピーを復元','さらに表示','記録なし','ログイン状態と元画像をご確認ください。','元の記事を保持し、新しい URL で復元します。'],
})[locale.value])
type Entry = {id:string; title:string; savedAt:string}
const auth = useAuthStore()
const router = useRouter()
const opened = ref(false)
const busy = ref(false)
const deleted = ref(false)
const error = ref(false)
const rows = ref<Entry[]>([])
const selected = ref<ArticleEditInput>()
const more = ref(false)
const base = '/api/v1/admin/article-revisions'
async function run(action: (token:string) => Promise<void>) {
  if (busy.value || !auth.token) return
  error.value = false
  busy.value = true
  try { await action(auth.token) } catch { error.value = true } finally { busy.value = false }
}
function load(trash:boolean, append=false) {
  void run(async token => {
    opened.value = true
    deleted.value = trash
    selected.value = undefined
    if (!append) rows.value = []
    const before = append ? '&before='+rows.value.at(-1)?.id : ''
    const page = await apiRequest<Entry[]>(base+'?deleted='+trash+before,{token})
    rows.value.push(...page)
    more.value = page.length === 30
  })
}
function preview(id:string) {
  void run(async token => {
    selected.value = await apiRequest<ArticleEditInput>(base+'/'+id,{token})
  })
}
function restore() {
  void run(async token => {
    if (!selected.value) return
    const copy = await createAdminArticle({...selected.value,slug:'restore-'+crypto.randomUUID(),status:'PRIVATE'},token)
    opened.value = false
    await router.push({name:'article-edit',params:{id:copy.id}})
  })
}
</script>
<template>
  <el-button @click="load(false)">{{ labels[0] }}</el-button>
  <el-dialog v-model="opened" :title="labels[0]" width="min(92vw, 720px)" append-to-body @closed="selected=undefined">
    <el-radio-group :model-value="deleted" :disabled="busy" @change="load($event===true)">
      <el-radio-button :value="false">{{ labels[1] }}</el-radio-button>
      <el-radio-button :value="true">{{ labels[2] }}</el-radio-button>
    </el-radio-group>
    <p v-if="error" role="alert">{{ labels[6] }}</p>
    <div v-loading="busy" class="versions">
      <p v-if="!busy && !rows.length">{{ labels[5] }}</p>
      <button v-for="row in rows" :key="row.id" type="button" :disabled="busy" @click="preview(row.id)">
        <span>{{ row.title }}</span><time>{{ new Date(row.savedAt).toLocaleString(locale) }}</time>
      </button>
      <el-button v-if="more" link @click="load(deleted,true)">{{ labels[4] }}</el-button>
    </div>
    <template v-if="selected">
      <h3>{{ selected.title }}</h3>
      <pre>{{ selected.markdown }}</pre>
      <small>{{ labels[7] }}</small>
      <el-button type="primary" :loading="busy" @click="restore">{{ labels[3] }}</el-button>
    </template>
  </el-dialog>
</template>
<style scoped>
.versions {margin:16px 0;max-height:32vh;overflow:auto;min-height:60px}
.versions button {display:flex;justify-content:space-between;gap:12px;width:100%;text-align:left;padding:12px 4px;border:0;border-bottom:1px solid var(--el-border-color);background:none;color:inherit;cursor:pointer}
.versions button:hover {color:var(--el-color-primary)}
time {flex:none}
pre {max-height:24vh;overflow:auto;white-space:pre-wrap;overflow-wrap:anywhere}
small {display:block;margin:12px 0}
</style>
