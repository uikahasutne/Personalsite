<script setup lang="ts">
import {computed,ref,watch} from 'vue';
import {artFor, crop, original, postKey, prepare, references, saveRule, source, storeAsset, useArt, type Asset, type Art} from './art';
import {coverFor, read, section, type Post} from './edition';
import {getArticle} from '../src/api/articles';
import {isValidMediaUrl} from '../src/lib/settings';
import {presets} from './theme';
const props=defineProps<{media:boolean}>();
const {rules,assets,unavailable}=useArt();
const mode=ref('demo');
const posts=ref<Post[]>([]);
const selected=ref('');
const category=ref(false);
const phase=ref('loading');
const message=ref('');
const busy=ref(false);
const filter=ref('');
const editing=ref<Asset>();
const visible=computed(()=>assets.value.filter(item=>[item.name,item.tags,item.folder].join(' ').toLowerCase().includes(filter.value.trim().toLowerCase())));
const post=computed(()=>posts.value.find(p=>p.slug===selected.value));
const key=computed(()=>postKey(mode.value,category.value?'category:'+post.value?.category:selected.value));
const saved=computed(()=>rules.value[key.value]??(!category.value&&post.value?artFor(post.value,mode.value):original));
const draft=ref<Art>({...original});
const custom=ref(false);
const broken=ref(false);
const cover=computed(()=>source(draft.value,post.value?coverFor(post.value,mode.value)??'':''));
const fullText=ref('');
watch([post,mode],async ([item,dataMode],_,cleanup)=>{
  fullText.value=item?.markdown??'';
  if(!item||dataMode!=='api')return;
  const controller=new AbortController();
  cleanup(()=>controller.abort());
  try{fullText.value=(await getArticle(item.slug,{signal:controller.signal})).markdown}
  catch{if(!controller.signal.aborted)message.value='正文暂时无法载入，仍可手动指定封面。'}
},{immediate:true});
const first=computed(()=>fullText.value.match(/!\[[^\]]*\]\((https:\/\/[^\s)]+|\/api\/v1\/media\/[a-f0-9]{32}|\/(?:hill|desk|train)\.png)\)/i)?.[1]);
const valid=computed(()=>{
  if(!custom.value)return true;
  try {return new URL(draft.value.image).protocol==='https:'&&/^https:\/\//i.test(draft.value.image)&&!broken.value}
  catch{return false}
});
watch(cover,()=>broken.value=false);
function reset(){
  draft.value={...saved.value};
  custom.value=/^https:/i.test(draft.value.image);
  message.value='';
}
watch([key,saved],reset,{flush:'sync'});
let run=0;
async function load(){
  const token=++run;
  phase.value='loading';
  try {
    const list=await read(mode.value,'',false);
    if(token!==run)return;
    posts.value=list.filter(p=>section(p,mode.value)===0);
    selected.value=posts.value[0]?.slug??'';
    phase.value='ready';
  }catch{if(token===run)phase.value='error'}
}
watch(mode,load,{immediate:true});
async function upload(event:Event){
  const input=event.target as HTMLInputElement;
  const file=input.files?.[0];input.value='';
  if(!file)return;
  busy.value=true;
  try{editing.value=await prepare(file);message.value='';}
  catch{message.value='无法读取图片，请使用 12 MB 以内的 JPEG、PNG 或 WebP。'}
  finally{busy.value=false}
}
async function persist(asset:Asset,remove=false){
  if(remove && !window.confirm('确定从本机素材库移除这张图片吗？'))return;
  busy.value=true;
  try {
    await storeAsset(asset,remove);
    if(!props.media&&!remove){draft.value.image=asset.id;custom.value=false}
    editing.value=undefined;
    message.value=remove?'已从本机素材库移除':'已存入本机素材库';
  }catch{message.value='保存失败，请检查引用和本机可用空间。'}
  finally{busy.value=false}
}
function save(clear=false){
  try{saveRule(key.value,clear?null:draft.value);reset();message.value=clear?'已恢复继承设置':'已应用到本机文章'}
  catch{message.value='保存失败，请检查浏览器存储。'}
}
</script>
<template>
  <section class="artdesk">
    <h1>{{ media?'图片素材':'文章封面与页头' }}</h1>
    <p>仅保存在当前浏览器。{{ media?'本地图片会生成缩略图和最长边 2000 像素的展示图。':'单篇设置优先于分类默认值。切换文章前请先应用。' }}</p>
    <p v-if="unavailable" role="alert">无法读取本机素材库，请允许站点存储。</p>
    <template v-if="!media">
      <div class="bar">
        <select v-model="mode" aria-label="文章来源"><option value="demo">演示文章</option><option value="api">公开文章</option></select>
        <select v-if="phase==='ready'&&posts.length" v-model="selected" aria-label="选择文章">
          <option v-for="item in posts" :key="item.slug" :value="item.slug">{{ item.title }}</option>
        </select>
        <label><input v-model="category" type="checkbox" />设为分类默认 · {{ post?.category }}</label>
      </div>
      <p v-if="phase==='error'" role="alert">公开文章读取失败。<button @click="load">重试</button></p>
      <p v-else-if="phase==='loading'">正在载入文章…</p>
      <p v-else-if="!post">暂无可设置的文章</p>
      <div v-else class="layout">
        <div>
          <div class="preview" :class="[draft.layout,{bare:!cover||broken}]">
            <img v-if="cover && draft.layout!=='plain'" :key="cover" :src="cover" :style="{objectPosition:crop(draft)}" referrerpolicy="no-referrer" alt="" @error="broken=true" />
            <div><h2>{{ post.title }}</h2>{{ post.category }} · {{ post.date }}</div>
          </div>
          <div class="listing">
            <div><strong>{{ post.title }}</strong><p>{{ post.excerpt }}</p></div>
            <img v-if="cover" :key="cover" :src="cover" referrerpolicy="no-referrer" :style="{objectPosition:crop(draft)}" alt="" @error="broken=true" />
          </div>
        </div>
        <div class="settings">
          <label>页头排版<select v-model="draft.layout"><option value="split">左右分栏</option><option value="wide">全宽横幅</option><option value="plain">纯文字</option></select></label>
          <label>封面来源<select :value="custom?'url':draft.image" @change="custom=($event.target as HTMLSelectElement).value==='url';draft.image=custom?'':($event.target as HTMLSelectElement).value">
            <option value="">原始封面</option><option value="none">无图</option>
            <option v-for="item in presets" :key="item.src" :value="item.src">{{ item.name }}</option>
            <option v-for="item in assets" :key="item.id" :value="item.id">{{ item.name }}</option>
            <option v-if="isValidMediaUrl(draft.image)" :value="draft.image">正文配图</option>
            <option value="url">HTTPS 图片链接</option>
          </select></label>
          <input v-if="custom" v-model.trim="draft.image" maxlength="1024" placeholder="https://" aria-label="封面网址" />
          <button v-if="first" @click="draft.image=first;custom=first.startsWith('https:')">采用正文首图</button>
          <small v-if="!valid||broken" role="alert">请检查 HTTPS 地址及图片是否可用。</small>
          <label v-for="axis in (['x','y'] as const)" :key="axis">{{ axis==='x'?'水平焦点':'垂直焦点' }} {{ draft[axis] }}%<input v-model.number="draft[axis]" type="range" min="0" max="100" /></label>
          <button class="primary" :disabled="!valid||broken" @click="save()">应用到本机文章</button>
          <div class="bar">
            <button @click="reset">放弃修改</button><button :disabled="!rules[key]" @click="save(true)">移除设置</button>
            <a :href="'/d/articles?mode='+mode+'&post='+encodeURIComponent(selected)" target="_blank">查看文章 ↗</a>
          </div>
        </div>
      </div>
    </template>
    <p v-if="message" role="status">{{ message }}</p>
    <div class="bar">
      <h2>{{ media?'素材库':'从素材库选择' }}</h2>
      <label class="upload">＋ 导入图片<input type="file" accept="image/jpeg,image/png,image/webp" :disabled="busy" @change="upload" /></label>
      <input v-model="filter" type="search" placeholder="搜索名称、文件夹或标签" aria-label="搜索图片" />
    </div>
    <form v-if="editing" class="metadata" @submit.prevent="persist(editing)">
      <img :src="editing.thumb" alt="" />
      <div class="settings">
        <small>原图 {{ editing.width }} × {{ editing.height }}</small>
        <label>名称<input v-model.trim="editing.name" maxlength="100" required /></label>
        <label>文件夹<input v-model.trim="editing.folder" maxlength="60" /></label>
        <label>标签<input v-model.trim="editing.tags" maxlength="120" /></label>
        <label>来源与许可<input v-model.trim="editing.license" maxlength="300" /></label>
        <small v-for="refKey in references(editing.id)" :key="refKey">引用 · {{ refKey }}</small>
        <div class="bar">
          <button :disabled="busy||!editing.name" class="primary">保存图片</button>
          <button type="button" @click="editing=undefined">取消</button>
          <button v-if="media&&assets.some(a=>a.id===editing?.id)" type="button" :disabled="busy||!!references(editing.id).length" @click="persist(editing,true)">移除未引用图片</button>
        </div>
      </div>
    </form>
    <div class="tiles">
      <button v-for="item in visible" :key="item.id" @click="media?editing={...item}:(draft.image=item.id,custom=false)">
        <img :src="item.thumb" alt="" />{{ item.name }}
        <small>{{ item.folder }} · {{ references(item.id).length }} 处引用</small>
      </button>
    </div>
    <p v-if="!visible.length">{{ filter?'没有匹配图片':'还没有本机素材。可导入 JPEG、PNG 或 WebP。' }}</p>
  </section>
</template>
<style scoped>
.artdesk{max-width:1180px;margin:auto;overflow-wrap:anywhere}
h1{font-size:24px;margin:0}h2{font-size:18px}
p,small{color:#63746e}
.bar{display:flex;align-items:center;gap:10px 16px;flex-wrap:wrap;margin:16px 0}
input,select{font:inherit;color:inherit;accent-color:#286355;min-width:0;max-width:100%}
select,input:not([type=range],[type=checkbox]){padding:8px;border-radius:6px;border:1px solid #cfdad4;background:white}
button,.upload{color:#286355;min-height:36px}
.primary,.upload{background:#286355;color:white;padding:9px 16px;border-radius:7px}
.upload{position:relative;overflow:hidden;cursor:pointer}
.upload:focus-within{outline:2px solid #286355}
.upload input{position:absolute;inset:0;opacity:0;cursor:pointer;width:100%}
.layout,.metadata{display:grid;grid-template-columns:minmax(0,1fr) minmax(260px,30%);gap:3vw;border-block:1px solid #dee6e2;padding:24px 0}
.settings,.settings label{display:grid;gap:8px;min-width:0;align-content:start}
.settings{gap:14px}.settings .bar{margin:0}
img{width:100%;display:block;object-fit:cover}
.preview{background:#f9f7f0;padding:5%;display:grid;grid-template-columns:42% 1fr;align-items:center;gap:4%;color:#342f29;border-radius:10px}
.preview img{grid-area:1/2;height:clamp(190px,19vw,320px);border-radius:8px}
.preview h2{font:600 clamp(21px,2.2vw,36px)/1.4 Georgia,serif;margin:0 0 10px}
.preview.plain,.preview.bare,.preview.wide{display:block}
.preview.wide:not(.bare){position:relative;isolation:isolate;overflow:hidden;color:white;background:#142735;padding-top:25%}
.wide img,.wide:not(.bare)::after{position:absolute;inset:0;height:100%;z-index:-2}
.wide:not(.bare)::after{content:'';background:linear-gradient(transparent,#071822e8);z-index:-1}
.listing{display:flex;gap:5%;align-items:center;margin-top:20px}
.listing img{width:35%;aspect-ratio:1.55;border-radius:8px}
.listing p{display:-webkit-box;-webkit-box-orient:vertical;-webkit-line-clamp:2;overflow:hidden}
.tiles{display:grid;grid-template-columns:repeat(auto-fill,minmax(175px,1fr));gap:22px}
.tiles button{text-align:left;overflow-wrap:anywhere}
.tiles img{aspect-ratio:1.55;border-radius:8px;margin-bottom:8px}
.tiles small{display:block}
.metadata{grid-template-columns:minmax(0,320px) 1fr;margin-bottom:24px}
[role=alert]{color:#a34525}
@media(max-width:1000px){.layout,.metadata{grid-template-columns:minmax(0,1fr)}}
</style>
