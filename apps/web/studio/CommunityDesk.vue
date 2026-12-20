<script setup lang="ts">
import {computed,ref} from 'vue';
import {useRoute} from 'vue-router';
import {isSafeHttpsUrl} from '../src/api/profile';
const props=defineProps<{mode:string}>();
const route=useRoute();
const board=computed(()=>route.query.tab==='board');
const category=ref('');
const retry=ref(false);
const samples=[
  {name:'Innei',url:'https://innei.in/',category:'手记',intro:'设计、开发和日常记录。'},
  {name:'Fuwari',url:'https://fuwari.vercel.app/',category:'主题',intro:'简洁的图文排版与阅读体验。'},
  {name:'Mizuki',url:'https://mizuki.mysqil.com/',category:'主题',intro:'个人主页与博客主题。'}
];
const sites=computed(()=>props.mode==='empty'?[]:samples.filter(s=>!category.value||category.value===s.category));
const site=ref({name:'',url:'',intro:''});
const preview=ref(false);
const invalid=ref(false);
function inspect(){
  invalid.value=!site.value.name.trim() || !isSafeHttpsUrl(site.value.url);
  preview.value=!invalid.value;
}
type Message={id:number;name:string;text:string;replies:{name:string;text:string}[]};
const messages=ref<Message[]>(props.mode==='empty'?[]:[{id:1,name:'晚风',text:props.mode==='long'?'沿着海边的小路散步。'.repeat(30):'喜欢这里的窗景。你一般在什么时间拍照？',replies:[{name:'站长',text:'日落前一小时，光线刚好。'}]}]);
const nickname=ref('');
const body=ref('');
const replyTo=ref<Message>();
const editor=ref<HTMLTextAreaElement>();
function post(){
  const entry={name:nickname.value.trim(),text:body.value.trim()};
  if(!entry.name||!entry.text)return;
  if(replyTo.value)replyTo.value.replies.push(entry);
  else messages.value.unshift({...entry,id:messages.value.length+1,replies:[]});
  body.value='';
  replyTo.value=undefined;
}
</script>
<template>
  <div class="tabs">
    <h1>{{ board?'留言板':'友链' }}</h1>
    <RouterLink :to="{query:{...route.query,tab:board?undefined:'board'}}">{{ board?'友链':'留言板' }} →</RouterLink>
  </div>
  <p v-if="mode==='api'" role="status">{{ board?'留言板':'友链' }}尚未接入公开服务。</p>
  <p v-else-if="mode==='loading'" role="status">正在载入…</p>
  <p v-else-if="mode==='error'&&!retry" role="alert">暂时无法加载。<button @click="retry=true">重试</button></p>
  <div v-else class="desk">
    <aside>
      <img :src="board?'/train.png':'/hill.png'" alt="" />
      <p>{{ board?'演示留言仅在当前页面可见，离开后清空。':'示例站点来自设计参考。申请仅供预览，不会发送。' }}</p>
      <form v-if="board" @submit.prevent="post">
        <button v-if="replyTo" type="button" @click="replyTo=undefined">回复 {{ replyTo.name }} · 取消</button>
        <label>昵称<input v-model="nickname" maxlength="24" required /></label>
        <label>留言<textarea ref="editor" v-model="body" maxlength="500" required rows="4" /></label>
        <button :disabled="!nickname.trim()||!body.trim()">{{ replyTo?'添加回复':'添加留言' }}</button>
        <small>{{ body.length }} / 500</small>
      </form>
      <details v-else>
        <summary>申请友链</summary>
        <form @submit.prevent="inspect" @input="preview=false;invalid=false">
          <label>站点名称<input v-model="site.name" required maxlength="40" /></label>
          <label>网址<input v-model.trim="site.url" placeholder="https://" required /></label>
          <label>简介<textarea v-model="site.intro" maxlength="100" /></label>
          <button>预览申请</button>
          <p v-if="invalid" role="alert">请填写站点名称和有效的 HTTPS 地址。</p>
          <div v-if="preview" role="status"><strong>{{ site.name }}</strong><p>{{ site.url }}</p>{{ site.intro }}</div>
        </form>
      </details>
    </aside>
    <section v-if="board" aria-live="polite">
      <p v-if="!messages.length">还没有留言。</p>
      <article v-for="item in messages" :key="item.id">
        <h2>{{ item.name }}</h2>
        <p>{{ item.text }}</p>
        <blockquote v-for="(reply,i) in item.replies" :key="i"><b>{{ reply.name }}</b><p>{{ reply.text }}</p></blockquote>
        <button @click="replyTo=item;editor?.focus()">回复</button>
      </article>
    </section>
    <section v-else>
      <div class="filters">
        <button v-for="kind in ['', '手记','主题']" :key="kind" :aria-pressed="category===kind" @click="category=kind">{{ kind||'全部' }}</button>
      </div>
      <p v-if="!sites.length">还没有公开友链。</p>
      <article v-for="entry in sites" :key="entry.url">
        <small>{{ entry.category }}</small>
        <h2><a :href="entry.url" target="_blank" rel="noopener noreferrer">{{ entry.name }} ↗</a></h2>
        <p>{{ entry.intro }}</p>
      </article>
    </section>
  </div>
</template>
<style scoped>
.tabs,.filters {display:flex;gap:24px;align-items:baseline}
.tabs {margin-bottom:26px}
h1 {font:normal clamp(34px,3.6vw,52px)/1.25 var(--title)}
.desk {display:grid;grid-template-columns:32% minmax(0,1fr);gap:9%;border-top:1px solid var(--edge);padding-top:32px}
img {width:100%;aspect-ratio:1.8;border-radius:9px}
aside p {font-size:14px;margin:16px 0}
form {display:grid;gap:12px;grid-template-columns:1fr auto;align-items:center;margin-top:14px}
form :is(label,p,div) {grid-column:1/-1;min-width:0}
input,textarea {display:block;margin-top:4px;width:100%;border:1px solid var(--edge);padding:8px 12px;background:var(--paper);color:inherit;font:inherit;border-radius:6px;resize:vertical}
button,summary,.tabs a {color:var(--accent);text-align:left}
button:disabled {opacity:.5;cursor:default}
.filters button[aria-pressed=true] {text-decoration:underline;text-underline-offset:8px}
article {padding:20px 0;border-bottom:1px solid var(--edge)}
h2 {font:normal 25px var(--title);margin:4px 0 8px}
article p {white-space:pre-wrap}
blockquote {margin:16px 0 0;padding-left:18px;border-left:2px solid var(--edge);font-size:14px}
@media(max-width:740px){
.desk {display:block;padding-top:16px}
aside {margin-bottom:24px}
img {aspect-ratio:2.8}
}
</style>
