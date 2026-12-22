<script setup lang="ts">
import {computed, ref, watch} from 'vue';

const props=defineProps<{category:string}>();
const kinds=['日记','随想','足迹','动漫','影视','游戏'];
const categories=computed(()=>props.category==='日常'?kinds.slice(0,2):[props.category]);
const trip=computed(()=>props.category==='足迹');
const media=computed(()=>!trip.value && props.category!=='日常');
const key='studio.life.journal.v1';
function blank(){
  const now=new Date();
  return {id:'',kind:categories.value[0]!,date:new Date(now.getTime()-now.getTimezoneOffset()*60000).toISOString().slice(0,10),
    title:'',text:'',place:'',weather:'',mood:'',score:'',image:'',status:''};
}
type RecordItem=ReturnType<typeof blank>;
const draft=ref(blank());
const records=ref<RecordItem[]>([]);
const feedback=ref('');
const error=ref('');
const editing=ref(false);
const year=ref('');
const query=ref('');
const pending=ref('');
const subset=computed(()=>records.value.filter(r=>categories.value.includes(r.kind)));
const years=computed(()=>Array.from(new Set(subset.value.map(r=>r.date.slice(0,4)))));
const visible=computed(()=>subset.value.filter(r=>r.date.startsWith(year.value)&&
  [r.title,r.text,r.place,r.kind,r.mood,r.status].join(' ').toLowerCase().includes(query.value.trim().toLowerCase())));
const copy={add:'添加本机记录',save:'保存到本机',cancel:'取消',edit:'编辑',remove:'移除',confirm:'确认移除',year:'全部年份',search:'搜索本机记录',
  hint:'仅保存在此浏览器，不公开。',date:'日期',text:'记录',place:'地点',weather:'天气',mood:'心情',score:'评分（0–10）',status:'进度',photo:'旅途照片',local:'本机记录'};
function read(){
  const rows:unknown=JSON.parse(localStorage.getItem(key)??'[]');
  if(!Array.isArray(rows)||!rows.every(r=>r&&Object.keys(blank()).every(k=>typeof r[k]==='string')&&
    kinds.includes(r.kind)&&(!r.image||r.image.startsWith('data:image/jpeg;base64,'))))throw Error();
  return rows as RecordItem[];
}
function refresh(){
  try{records.value=read();error.value='';}
  catch{error.value='本机记录读取失败，请检查浏览器存储。';}
}
watch(()=>props.category,()=>{
  year.value=query.value=pending.value=feedback.value='';
  editing.value=false;
  refresh();
},{immediate:true});
function edit(item=blank()){
  feedback.value=pending.value='';
  draft.value={...item};
  editing.value=true;
}
function save(remove=false){
  if(!remove&&(!draft.value.title.trim()||!draft.value.date))return;
  try{
    const current=read();
    const id=remove?pending.value:draft.value.id;
    const original=records.value.find(r=>r.id===id);
    if(id&&JSON.stringify(original)!==JSON.stringify(current.find(r=>r.id===id))){
      error.value='该记录已在其他页面修改。请保留编辑内容并刷新页面。';
      return;
    }
    const next=current.filter(r=>r.id!==id);
    if(!remove)next.unshift({...draft.value,id:id||crypto.randomUUID()});
    next.sort((a,b)=>b.date.localeCompare(a.date));
    localStorage.setItem(key,JSON.stringify(next));
    records.value=next;
    year.value=query.value=pending.value=error.value='';
    editing.value=false;
    feedback.value=remove?'已移除本机记录':'记录已保存在本机';
  }catch{error.value='保存失败，请检查本机存储空间。';}
}
const busy=ref(false);
async function photo(event:Event){
  const input=event.target as HTMLInputElement;
  const file=input.files?.[0];
  input.value='';
  if(!file)return;
  const target=draft.value;
  busy.value=true;
  try{
    if(!['image/png','image/jpeg','image/webp'].includes(file.type)||file.size>10000000)throw Error();
    const bitmap=await createImageBitmap(file);
    const scale=Math.min(1,840/Math.max(bitmap.width,bitmap.height));
    const canvas=document.createElement('canvas');
    canvas.width=Math.max(1,Math.round(bitmap.width*scale));
    canvas.height=Math.max(1,Math.round(bitmap.height*scale));
    canvas.getContext('2d')!.drawImage(bitmap,0,0,canvas.width,canvas.height);
    bitmap.close();
    target.image=canvas.toDataURL('image/jpeg',.8);
    error.value='';
  }catch{error.value='请使用不超过 10 MB 的 PNG、JPEG 或 WebP 图片。';}
  finally{busy.value=false;}
}
</script>
<template>
  <section class="journal" :aria-label="copy.local">
    <div v-if="!editing" class="bar">
      <button class="write-local" @click="edit()">
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
          <path d="M13 5H6a3 3 0 0 0-3 3v10a3 3 0 0 0 3 3h10a3 3 0 0 0 3-3v-6" />
          <path d="m9 15 1-4 8-8a2.12 2.12 0 0 1 3 3l-8 8-4 1ZM16 5l3 3" />
        </svg>
        {{ copy.add }}
      </button>
      <template v-if="subset.length">
        <select v-model="year" aria-label="记录年份">
          <option value="">{{ copy.year }}</option>
          <option v-for="y in years" :key="y">{{ y }}</option>
        </select>
        <input v-model="query" type="search" :placeholder="copy.search" :aria-label="copy.search" />
      </template>
      <small>{{ copy.hint }}</small>
    </div>
    <form v-else @submit.prevent="save()">
      <div class="bar">
        <label v-if="categories.length>1">类型<select v-model="draft.kind"><option v-for="type in categories" :key="type">{{ type }}</option></select></label>
        <label>{{ copy.date }}<input v-model="draft.date" type="date" required /></label>
        <label>{{ trip?'城市':media?'作品名称':'标题' }}<input v-model.trim="draft.title" maxlength="80" required /></label>
        <template v-if="media">
          <label>{{ copy.score }}<input v-model="draft.score" inputmode="decimal" pattern="([0-9](\.[0-9])?|10(\.0)?)" maxlength="4" /></label>
          <label>{{ copy.status }}<input v-model="draft.status" maxlength="24" /></label>
        </template>
        <template v-else>
          <label v-if="!trip">{{ copy.place }}<input v-model="draft.place" maxlength="48" /></label>
          <label>{{ copy.weather }}<input v-model="draft.weather" maxlength="12" /></label>
          <label>{{ copy.mood }}<input v-model="draft.mood" maxlength="24" /></label>
        </template>
      </div>
      <label>{{ copy.text }}<textarea v-model="draft.text" rows="4" maxlength="5000" /></label>
      <label v-if="trip">{{ copy.photo }}<input type="file" accept="image/png,image/webp,image/jpeg" :disabled="busy" @change="photo" /></label>
      <img v-if="draft.image" :src="draft.image" alt="照片预览" />
      <button v-if="draft.image" type="button" @click="draft.image=''">移除图片</button>
      <div class="bar">
        <button type="submit" :disabled="busy||!draft.title.trim()">{{ copy.save }}</button>
        <button type="button" @click="editing=false">{{ copy.cancel }}</button>
        <small>{{ copy.hint }}</small>
      </div>
    </form>
    <p v-if="error" role="alert">{{ error }}</p>
    <p v-else-if="feedback" role="status">{{ feedback }}</p>
    <template v-if="!editing&&subset.length">
      <small>{{ copy.local }} · {{ visible.length }} 条</small>
      <article v-for="item in visible" :key="item.id">
        <small>{{ [item.date,item.kind,item.place,item.weather,item.mood,item.status,item.score&&item.score+' / 10'].filter(Boolean).join(' · ') }}</small>
        <h3>{{ item.title }}</h3>
        <p v-if="item.text">{{ item.text }}</p>
        <img v-if="item.image" :src="item.image" :alt="item.title" />
        <div class="bar">
          <template v-if="pending===item.id">
            <button @click="save(true)">{{ copy.confirm }}</button>
            <button @click="pending=''">{{ copy.cancel }}</button>
          </template>
          <template v-else>
            <button @click="edit(item)">{{ copy.edit }}</button>
            <button @click="pending=item.id">{{ copy.remove }}</button>
          </template>
        </div>
      </article>
    </template>
  </section>
</template>
<style scoped>
.journal {margin-bottom:1.6rem;clear:both;font-size:14px;overflow-wrap:anywhere}
.bar {display:flex;align-items:center;gap:8px 20px;flex-wrap:wrap}
label {display:grid;gap:4px;min-width:0;margin-bottom:12px;color:var(--muted)}
input,textarea,select {min-width:0;max-width:100%;border:1px solid var(--edge);padding:8px;color:var(--ink);background:var(--paper);border-radius:5px;font:inherit}
textarea {resize:vertical}
button {color:var(--accent);min-height:40px}
.write-local {
  display:inline-flex;align-items:center;gap:9px;min-height:44px;padding:0 17px;
  border-radius:13px;color:var(--paper);background:var(--accent);font-weight:500;
  transition:background .18s;
}
.write-local:hover {background:color-mix(in srgb,var(--accent) 84%,var(--ink));color:var(--paper)}
.write-local:focus-visible {outline:2px solid var(--accent);outline-offset:3px}
small {color:var(--muted)}
article {border-left:2px solid var(--edge);padding:8px 0 0 22px;margin:18px 0}
h3 {font:500 23px/1.6 var(--title)}
p {white-space:pre-wrap;line-height:1.85;max-width:66ch}
img {width:min(100%,480px);height:auto;border-radius:8px}
</style>
