<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ElDialog } from 'element-plus'
import { apiRequest, ApiError } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { useI18n } from '@/i18n'

const { locale } = useI18n()
const auth = useAuthStore()
const text = computed(() => ({
  'zh-CN': {
    title:'更新站点', saved:'已保存到本地', later:'暂不更新', review:'检查并更新', confirm:'确认更新公网', check:'仅试构建',
    info:'将以本机当前保存的全部公开内容更新站点，包括撤稿、个人简介、站点设置和引用的图片。草稿、私密内容及未保存的编辑不会上传。',
    counts:['文章','笔记','动态','其他条目'],last:'后台上次发布',same:'公开数据与上次后台发布一致。',loading:'正在核对公开内容…',
    checking:'核对版本',backup:'备份数据和图片',build:'构建与安全检查',upload:'上传至 Cloudflare Pages',verify:'正在核验公网资源',unverified:'文件已上传，公网校验未通过。请先刷新站点并核对资源，避免重复上传。',
    success:'公网更新成功',checked:'试构建通过，未上传。',failed:'操作未完成，请检查本地服务、备份和 Cloudflare 登录状态，再重新检查。',changed:'内容已变化或确认已过期，请重新检查。', retry:'重新检查', close:'关闭', unavailable:'暂时无法读取公开内容，请检查本地服务并确保至少发布了一篇稿件。',active:'更新中',
  },
  'en-US': {
    title:'Update site',saved:'Saved locally',later:'Later',review:'Review changes',confirm:'Deploy to production',check:'Build only',
    info:'Replaces the entire site, including removals, profile, settings and referenced images. Drafts, private posts and unsaved changes are excluded.',
    counts:['Articles','Notes','Moments','Other entries'],last:'Last admin release',same:'Content matches the last admin release.',loading:'Checking public content…',
    checking:'Checking revision',backup:'Backing up',build:'Building and validating',upload:'Uploading to Cloudflare Pages',verify:'Verifying live assets',unverified:'Uploaded, but live verification failed. Check the site and cache.',
    success:'Site deployed',checked:'Build passed. Nothing uploaded.',failed:'Check local services, backups and Cloudflare login.',changed:'Content changed or confirmation expired. Review again.',retry:'Review again',close:'Close',unavailable:'Check local services and publish at least one post.',active:'Updating',
  },
  'ja-JP': {
    title:'サイト更新',saved:'ローカルに保存しました',later:'後で',review:'内容を確認',confirm:'本番に反映',check:'ビルドのみ',
    info:'公開停止、プロフィール、設定、参照画像を含むサイト全体を更新します。下書き、非公開記事、未保存の変更は含みません。',
    counts:['記事','ノート','近況','その他'],last:'前回の管理画面からの公開',same:'前回と同じ公開内容です。',loading:'公開内容を確認中…',
    checking:'変更を確認中',backup:'バックアップ中',build:'ビルドと検証',upload:'Cloudflare Pages に転送中',verify:'公開ファイルを確認中',unverified:'転送済みですが、公開ファイルを確認できません。',
    success:'更新しました',checked:'ビルド成功。未送信です。',failed:'サービス、バックアップ、Cloudflare ログインを確認してください。',changed:'内容の変更または確認期限切れです。',retry:'再確認',close:'閉じる',unavailable:'サービスと公開記事の有無を確認してください。',active:'更新中',
  },
})[locale.value])
type Mode = 'check' | 'publish'
type Stage = 'checking' | 'backup' | 'build' | 'upload' | 'verify'
type Job = {id:string;active:boolean;mode:Mode;stage:Stage|'success'|'changed'|'failed';failedAt?:Stage}
type State = {job:Job|null;last:{revision:string;time:string}|null}
type Review = State & {articles:number;notes:number;moments:number;other:number;ticket:string;revision:string}
const key = 'blog.pending-public-content'
const pending=ref(localStorage.getItem(key))
const prompt=ref(false)
const open=ref(false)
const busy=ref(false)
const review=ref<Review>()
const job=ref<Job|null>(null)
const error=ref('')
const last=ref<State['last']>(null)
const counts=computed(()=>review.value ? [review.value.articles,review.value.notes,review.value.moments,review.value.other]:[])
let timer:number|undefined
let stopped=false
let reviewedChange:string|null=null
function saved(){
  pending.value=crypto.randomUUID()
  localStorage.setItem(key,pending.value)
  prompt.value=true
  if (open.value && review.value) error.value=text.value.changed
  review.value=undefined
}
function request<T>(path:string,body:object={}){
  return apiRequest<T>('/local-release/'+path,{token:auth.token??undefined,method:'POST',body})
}
async function status(){
  window.clearTimeout(timer)
  if(stopped || !auth.token) return
  try{
    const state=await request<State>('status')
    last.value=state.last
    if (job.value?.active && state.job?.id !== job.value.id && !state.job?.active) {
      job.value=null
      error.value=text.value.failed
    }
    if(state.job?.active || job.value?.id===state.job?.id){
      job.value=state.job
      if(job.value?.active) timer=window.setTimeout(status,1200)
      else if(job.value?.stage==='success' && job.value.mode==='publish' &&
        reviewedChange===localStorage.getItem(key)){
        localStorage.removeItem(key)
        pending.value=null
      }
    }
  }catch{
    if(job.value?.active) timer=window.setTimeout(status,4000)
  }
}
async function inspect(){
  open.value=true
  prompt.value=false
  if(job.value?.active || busy.value) return
  job.value=null
  review.value=undefined
  error.value=''
  busy.value=true
  reviewedChange=localStorage.getItem(key)
  try{
    const data=await request<Review>('review')
    last.value=data.last
    review.value=data
  }catch(e){
    if(e instanceof ApiError && e.status===409) await status()
    if(!job.value) error.value=text.value.unavailable
  }finally{busy.value=false}
}
async function start(mode:Mode){
  if(!review.value || busy.value) return
  busy.value=true
  try{
    const res=await request<State>('start',{mode,ticket:review.value.ticket})
    job.value=res.job
    void status()
  }catch(e){
    error.value=e instanceof ApiError && e.status===409?text.value.changed:text.value.failed
  }finally{busy.value=false;review.value=undefined}
}
function syncPending(){pending.value=localStorage.getItem(key)}
onMounted(()=>{
  window.addEventListener('public-content-saved',saved)
  window.addEventListener('storage',syncPending)
  void status()
})
watch(()=>auth.token,token=>{if(token) void status()})
onBeforeUnmount(()=>{
  stopped=true
  window.clearTimeout(timer)
  window.removeEventListener('public-content-saved',saved)
  window.removeEventListener('storage',syncPending)
})
</script>
<template>
  <button class="release-entry" :class="{pending}" @click="inspect">{{ job?.active ? text.active : text.title }}</button>
  <Teleport to="body">
    <div v-if="prompt && auth.hasSession && !open" class="release-notice" role="status">
      <strong>{{ text.saved }}</strong>
      <el-button text @click="prompt=false">{{ text.later }}</el-button>
      <el-button type="primary" @click="inspect">{{ text.review }}</el-button>
    </div>
  </Teleport>
  <el-dialog v-model="open" :title="text.title" width="min(92vw, 480px)" append-to-body>
    <div class="release">
      <a href="https://metalpoison.loc.cc/" target="_blank" rel="noopener noreferrer">metalpoison.loc.cc ↗</a>
      <small v-if="last">{{ text.last }} · {{ new Date(last.time).toLocaleString(locale) }}</small>
      <p v-if="busy">{{ text.loading }}</p>
      <p v-else-if="error" role="alert">{{ error }}</p>
      <template v-else-if="review">
        <div class="counts">
          <div v-for="(count,i) in counts" :key="i"><strong>{{ count }}</strong>{{ text.counts[i] }}</div>
        </div>
        <p>{{ text.info }}</p>
        <small v-if="last?.revision===review.revision">{{ text.same }}</small>
      </template>
      <div v-else-if="job" role="status">
        <p v-if="job.stage==='success'">{{ job.mode==='publish'?text.success:text.checked }}</p>
        <p v-else-if="job.stage==='changed'">{{ text.changed }}</p>
        <p v-else-if="job.stage==='failed' && job.failedAt==='verify'">{{ text.unverified }}</p>
        <p v-else-if="job.stage==='failed'">{{ job.failedAt?text[job.failedAt]:'' }} · {{ text.failed }}</p>
        <p v-else>{{ text[job.stage] }}…</p>
      </div>
    </div>
    <template #footer>
      <div class="release-buttons">
        <el-button @click="open=false">{{ review?text.later:text.close }}</el-button>
        <template v-if="review && !busy">
          <el-button @click="start('check')">{{ text.check }}</el-button>
          <el-button type="primary" @click="start('publish')">{{ text.confirm }}</el-button>
        </template>
        <el-button v-else-if="!busy && !job?.active" @click="inspect">{{ text.retry }}</el-button>
      </div>
    </template>
  </el-dialog>
</template>
<style scoped>
.release-entry {color:var(--accent);background:none;border:1px solid currentColor;border-radius:8px;padding:6px 10px;cursor:pointer;font:inherit;font-size:13px;white-space:nowrap}
.pending::before {content:'';display:inline-block;width:7px;height:7px;border-radius:50%;background:#d28b39;margin-right:6px}
.release-notice {position:fixed;z-index:2010;bottom:22px;right:3vw;max-width:94vw;display:flex;flex-wrap:wrap;gap:8px;align-items:center;padding:12px 16px;background:var(--el-bg-color);color:var(--el-text-color-primary);box-shadow:var(--el-box-shadow);border:1px solid var(--el-border-color);border-radius:14px;font-size:14px}
.release a {color:var(--el-color-primary);font-weight:600}
.release small {display:block;color:var(--el-text-color-regular);margin-top:8px}
.release p {line-height:1.8}
.counts {display:grid;grid-template-columns:repeat(4,1fr);gap:5px;margin:20px 0;text-align:center;background:var(--el-fill-color-light);border-radius:12px;padding:15px 4px}
.counts strong {display:block;font-size:23px;margin-bottom:6px}
.release-buttons {display:flex;justify-content:flex-end;gap:8px;flex-wrap:wrap}
.release-buttons .el-button,.release-notice .el-button {margin:0}
</style>
