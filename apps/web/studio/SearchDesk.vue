<script setup lang="ts">
import { computed,nextTick,onUnmounted,ref,watch } from 'vue';
import { useRoute,useRouter } from 'vue-router';
import { lookup,scopes,type Hit } from './search';
const props=defineProps<{mode:string;scene:string;disabled:boolean}>();
const emit=defineEmits<{open:[]}>();
const modal=ref<HTMLDialogElement>();
const input=ref<HTMLInputElement>();
const router=useRouter();
const route=useRoute();
const visible=ref(false);
const value=ref('');
const term=computed(()=>value.value.trim());
const scope=ref<typeof scopes[number]>('全部');
const hits=ref<Hit[]>([]);
const results=computed(()=>hits.value.filter(h=>scope.value==='全部'||scope.value===h.scope));
const active=ref(0);
const selected=computed(()=>results.value[active.value]);
const loading=ref(false);
const failure=ref('');
const limited=ref(false);
const attempt=ref(0);
const key='studio.history.'+(props.mode==='api'?'public':'demo');
const history=ref<string[]>([]);
function remember(items:string[]){
  history.value=items;
  try {localStorage.setItem(key,JSON.stringify(items))}catch{/* Session-only history. */}
}
function show(){
  if(props.disabled || document.querySelector('dialog[open]'))return;
  try{
    const stored=JSON.parse(localStorage.getItem(key)||'[]');
    if(Array.isArray(stored))history.value=stored.filter(v=>typeof v==='string').slice(0,6);
  }catch{/* Ignore invalid data. */}
  value.value='';
  scope.value='全部';
  attempt.value=0;
  emit('open');
  visible.value=true;
  modal.value?.showModal();
  input.value?.focus();
}
function shortcut(e:KeyboardEvent){
  if((e.metaKey||e.ctrlKey)&&e.key.toLowerCase()==='k'&&!props.disabled){
    e.preventDefault();
    if(visible.value)modal.value?.close();
    else show();
  }
}
window.addEventListener('keydown',shortcut);
onUnmounted(()=>window.removeEventListener('keydown',shortcut));
defineExpose({show});
watch(()=>route.fullPath,()=>modal.value?.close());
watch([term,visible,attempt],([q,open,retry],_,cleanup)=>{
  hits.value=[];
  failure.value='';
  limited.value=false;
  loading.value=open&&!!q;
  if(!loading.value||props.mode==='loading')return;
  const controller=new AbortController();
  const timer=setTimeout(async()=>{
    try{
      const data=await lookup(props.mode,q,retry>0,controller.signal);
      if(controller.signal.aborted)return;
      hits.value=data.hits;
      limited.value=data.limited;
      if(data.missing.length)failure.value=data.missing.join('、')+'暂时无法读取';
    }catch{if(!controller.signal.aborted)failure.value='暂时无法搜索'}
    finally{if(!controller.signal.aborted)loading.value=false}
  },props.mode==='api'?240:40);
  cleanup(()=>{controller.abort();clearTimeout(timer)});
});
watch(results,()=>{active.value=0;modal.value?.querySelector('.results')?.scrollTo(0,0)});
async function move(step:number){
  if(!results.value.length)return;
  active.value=(active.value+step+results.value.length)%results.value.length;
  await nextTick();
  document.getElementById('hit-'+active.value)?.scrollIntoView({block:'nearest'});
}
function go(hit?:Hit){
  if(!hit)return;
  remember([term.value,...history.value.filter(q=>q!==term.value)].slice(0,6));
  modal.value?.close();
  void router.push({path:hit.path,query:{scene:props.scene,mode:props.mode,...hit.query}});
}
function snippet(text:string,clip=false){
  const at=text.toLowerCase().indexOf(term.value.toLowerCase());
  const start=clip?Math.max(0,at-45):0;
  const end=clip?start+110:text.length;
  if(at<0)return [text.slice(0,end),'',''];
  return [(start?'…':'')+text.slice(start,at),text.slice(at,at+term.value.length),
    text.slice(at+term.value.length,end)+(end<text.length?'…':'')];
}
</script>
<template>
  <dialog ref="modal" aria-label="站内搜索" @close="visible=false" @click.self="modal?.close()">
    <div class="box">
      <div class="line">
        <svg viewBox="0 0 24 24"><circle cx="10" cy="10" r="7" /><path d="m15 15 6 6" /></svg>
        <input
          ref="input" v-model="value" type="text" role="combobox" aria-label="搜索内容" aria-controls="hits"
          :aria-expanded="!!term" :aria-activedescendant="selected?'hit-'+active:undefined"
          autocomplete="off" maxlength="80" placeholder="搜索文章、笔记、生活和项目" autofocus
          @keydown.down.prevent="move(1)" @keydown.up.prevent="move(-1)" @keydown.enter.prevent="!$event.isComposing&&go(selected)"
        />
        <button aria-label="关闭搜索" @click="modal?.close()">Esc</button>
      </div>
      <div class="filters">
        <button v-for="type in scopes" :key="type" :aria-pressed="scope===type" @click="scope=type;input?.focus()">{{ type }}</button>
      </div>
      <div v-if="!term" class="recent">
        <div v-if="history.length">最近搜索 <button @click="remember([])">清空记录</button></div>
        <button v-for="item in history" :key="item" @click="value=item;input?.focus()">{{ item }}</button>
        <p v-if="!history.length">{{ mode==='api'?'输入关键词查找已公开的内容。':'输入关键词，试试「海风」或「缓存」。' }}</p>
      </div>
      <p v-if="loading" role="status">搜索中…</p>
      <p v-else-if="failure" role="alert">{{ failure }} <button @click="attempt++">重试</button></p>
      <p v-else-if="term&&!results.length" role="status">没有找到匹配的内容，试试其他关键词或分类。</p>
      <div v-show="results.length" class="split">
        <div id="hits" class="results" role="listbox" aria-label="搜索结果">
          <button
            v-for="(hit,i) in results" :id="'hit-'+i" :key="hit.path+JSON.stringify(hit.query)"
            role="option" :aria-selected="active===i" tabindex="-1" @pointermove="active=i" @click="go(hit)"
          >
            <small>{{ hit.scope }} {{ hit.date }}</small>
            <strong><template v-for="(part,j) in snippet(hit.title)" :key="j"><mark v-if="j===1">{{ part }}</mark><template v-else>{{ part }}</template></template></strong>
          </button>
        </div>
        <div v-if="selected" class="preview">
          <h2>{{ selected.title }}</h2>
          <p><template v-for="(part,j) in snippet(selected.text,true)" :key="j"><mark v-if="j===1">{{ part }}</mark><template v-else>{{ part }}</template></template></p>
          <button @click="go(selected)">打开{{ selected.scope }} →</button>
        </div>
      </div>
      <small v-if="limited">仅显示前 20 条文章检索结果、最近 12 条动态和首 8 个项目中的匹配内容。</small>
      <small class="hint">↑ ↓ 选择  Enter 打开  Ctrl / ⌘ + K 切换搜索</small>
    </div>
  </dialog>
</template>
<style scoped>
dialog{width:min(760px,94vw);padding:0;border:none;border-radius:15px;max-height:85dvh;color:#243934;background:#fcfbf7;--muted:#526661;--accent:#17615b;--edge:#dfe5df;--focus:#e7efe9}
[data-theme=dark] dialog{color:#edf6f3;background:#192929;--muted:#b6c8c4;--accent:#99ded0;--edge:#354644;--focus:#28423e}
dialog::backdrop{background:#071b27a3}
.box{padding:10px 24px 18px}
.line,.filters,.recent div{display:flex;align-items:center;gap:16px;border-bottom:1px solid var(--edge)}
.line button,.recent div{color:var(--muted);font-size:13px}
input{flex:1;width:0;min-height:52px;background:none;border:0;font:inherit;color:inherit}
input:focus{outline:0}
.line:focus-within{border-color:var(--accent)}
.filters button{font-size:14px;padding:0 6px}
[aria-pressed=true]{box-shadow:inset 0 -2px var(--accent);color:var(--accent)}
.recent div{justify-content:space-between;border:none}
.recent>button{display:block;max-width:100%;text-align:left}
p{padding:22px 0;font-size:14px}
.split{display:grid;grid-template-columns:1fr 1fr;margin:12px 0}
.results,.preview{max-height:40dvh;min-width:0;overflow:auto}
.results{padding-right:10px}
.results button{display:block;width:100%;text-align:left;padding:9px 12px;border-radius:6px}
.results strong{display:block;font-weight:500;overflow:hidden;white-space:nowrap;text-overflow:ellipsis}
.results [aria-selected=true]{background:var(--focus)}
.preview{border-left:1px solid var(--edge);padding:10px 0 10px 20px}
.preview button,.recent div button,[role=alert] button{color:var(--accent)}
h2{font:normal 22px/1.5 var(--title);display:-webkit-box;-webkit-line-clamp:3;-webkit-box-orient:vertical;overflow:hidden}
mark{background:#ffdc8b;color:#362b14}
small{display:block;font-size:12px}
.hint{border-top:1px solid var(--edge);margin-top:10px;padding-top:12px}
@media(max-width:620px){
.box{padding:8px 14px}
.filters{gap:6px;justify-content:space-between}
.filters button{padding:0 3px}
.split{display:block}
.results{max-height:30dvh;padding:0}
.preview{border-left:none;border-top:1px solid var(--edge);padding:8px 0;max-height:22dvh}
.preview p{padding:3px 0;display:-webkit-box;-webkit-line-clamp:4;-webkit-box-orient:vertical;overflow:hidden}
.preview h2,.hint{display:none}
.line{gap:8px}
input{font-size:14px}
}
</style>
