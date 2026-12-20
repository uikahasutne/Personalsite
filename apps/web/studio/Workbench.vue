<script setup lang="ts">
import { computed, ref, watch, onUnmounted, defineAsyncComponent } from 'vue';
import ThemeDesk from './ThemeDesk.vue';
const ArtDesk=defineAsyncComponent(()=>import('./ArtDesk.vue'));
const OverviewDesk=defineAsyncComponent(()=>import('./OverviewDesk.vue'));
const DraftDesk=defineAsyncComponent(()=>import('./DraftDesk.vue'));
const entries=[
  {id:'overview',name:'概览',group:'工作台',path:'M3 3h7v7H3z M14 3h7v7h-7z M3 14h7v7H3z M14 14h7v7h-7z'},
  {id:'write',name:'文章草稿',group:'内容',path:'M14 5l5 5M4 20l5-1L21 7l-5-5L4 14zM12 21h9'},
  {id:'covers',name:'封面与页头',group:'排版',path:'M3 4h18v16H3z M11 4v16M5 9h4M5 13h3 M12 17l4-6 5 6'},
  {id:'media',name:'图片素材',group:'素材',path:'M3 7h14v14H3z M7 3h14v14 M3 17l5-5 4 4 2-2 3 3'},
  {id:'theme',name:'主题与壁纸',group:'外观',path:'M3 4h18v16H3z M3 16l5-5 4 4 3-3 6 6 M16 8h.1'},
];
const fromUrl=()=>entries.find(item=>item.id===new URLSearchParams(location.search).get('tab'))??entries[0]!;
const current=ref(fromUrl());
const collapsed=ref(localStorage.getItem('studio.compact')==='yes');
const mobile=ref(false);
function open(id:string){
  const target=entries.find(item=>item.id===id);
  if(target&&target!==current.value){
    history.pushState(null,'','/workbench?tab='+id);
    current.value=target;
    window.scrollTo(0,0);
  }
  mobile.value=false;
}
const back=()=>{current.value=fromUrl();mobile.value=false};
window.addEventListener('popstate',back);
onUnmounted(()=>window.removeEventListener('popstate',back));
const title=computed(()=>current.value.name+' · 沿海手记');
watch(title,value=>document.title=value,{immediate:true});
watch(collapsed,value=>localStorage.setItem('studio.compact',value?'yes':'no'));
</script>
<template>
  <div class="studio-shell" :class="{compact:collapsed,drawer:mobile}" @keydown.esc="mobile=false">
    <button v-if="mobile" class="veil" aria-label="关闭导航" @click="mobile=false" />
    <aside class="sidebar">
      <div class="rail">
        <a href="/d" target="_blank" aria-label="打开访客首页"><img src="/mark.svg" alt="" width="34" /></a>
        <button
          v-for="item in entries" :key="item.id" :aria-label="item.group" :title="item.group"
          :aria-pressed="item.id===current.id" @click="open(item.id)"
        >
          <svg viewBox="0 0 24 24"><path :d="item.path" /></svg>
        </button>
        <button class="collapse" :aria-label="collapsed?'展开侧栏':'折叠侧栏'" @click="collapsed=!collapsed">
          <svg viewBox="0 0 24 24"><path d="M3 4h18v16H3zM9 4v16" /></svg>
        </button>
      </div>
      <nav>
        <h2>沿海手记</h2>
        <template v-for="item in entries" :key="item.id">
          <small>{{ item.group }}</small>
          <button :aria-current="item.id===current.id?'page':undefined" @click="open(item.id)">{{ item.name }}</button>
        </template>
        <a href="/d" target="_blank">访问博客 ↗</a>
      </nav>
    </aside>
    <div class="workspace">
      <header class="crumb">
        <button class="hamburger" aria-label="打开导航" @click="mobile=true">☰</button>
        <span>{{ current.group }} / </span>{{ current.name }}
        <small>本机原型</small>
        <a href="/d" target="_blank">预览博客 ↗</a>
      </header>
      <main class="desk-body">
        <KeepAlive>
          <OverviewDesk v-if="current.id==='overview'" @open="open" />
          <DraftDesk v-else-if="current.id==='write'" />
          <ArtDesk v-else-if="current.id==='covers'||current.id==='media'" :key="current.id" :media="current.id==='media'" />
          <ThemeDesk v-else />
        </KeepAlive>
      </main>
    </div>
  </div>
</template>
<style>
*{box-sizing:border-box}
body{margin:0;font:14px/1.6 'Microsoft YaHei',sans-serif;color:#213731;background:#fff}
button,input,textarea,select{font:inherit;color:inherit}
button,a{cursor:pointer}
button{background:none;border:0;padding:0}
a{color:#286355;text-decoration:none}
button:disabled{cursor:default;opacity:.48}
:focus-visible{outline:2px solid #247765;outline-offset:3px}
</style>
<style scoped>
.studio-shell{display:grid;grid-template-columns:244px minmax(0,1fr)}
.workspace{min-width:0}
.sidebar{height:100dvh;display:flex;position:sticky;top:0;background:#f6f7f5;border-right:1px solid #e3e6e1;z-index:6}
.rail,nav{display:flex;flex-direction:column}
.rail{overflow:auto;flex-shrink:0;width:62px;align-items:center;padding:16px 0;gap:12px;border-right:1px solid #e3e6e1}
.rail a{margin-bottom:25px}
.rail button{flex-shrink:0;width:38px;height:38px;display:grid;place-items:center;border-radius:9px;color:#64716b}
svg{width:19px;fill:none;stroke:currentColor;stroke-width:1.65;stroke-linejoin:round;stroke-linecap:round}
.rail button[aria-pressed=true]{background:#28594f;color:white}
nav{flex:1;padding:16px;overflow:auto}
nav h2{font:600 18px/34px KaiTi,serif;letter-spacing:.1em;margin:0 0 16px 8px}
nav small{color:#69776f;margin:22px 10px 7px}
nav button,nav a{text-align:left;padding:9px 11px;border-radius:7px}
.sidebar button:hover,nav button[aria-current]{background:#e2ebe5;color:#205446}
nav a,.collapse{margin-top:auto}
.crumb{height:65px;display:flex;align-items:center;padding:0 3vw;border-bottom:1px solid #e7e9e6;font-size:13px}
.crumb span,.crumb small{color:#68756f}
.crumb small{margin-left:auto;margin-right:22px}
.desk-body{max-width:1510px;margin:auto;padding:30px 3vw}
.hamburger,.veil{display:none}
@media(min-width:821px){
.compact{grid-template-columns:62px minmax(0,1fr)}
.compact nav{display:none}
}
@media(max-width:820px){
.studio-shell{display:block}
.sidebar,.collapse{display:none!important}
.drawer .sidebar{display:flex!important;position:fixed;inset:0 auto 0 0;width:245px}
.veil{display:block;position:fixed;inset:0;background:#11262266;z-index:5}
.hamburger{display:block;font-size:21px;width:40px;text-align:left}
.crumb{height:56px;padding:0 16px}
.desk-body{padding:20px 16px}
.crumb small{margin-right:10px}
}
@media(max-width:460px){.crumb span{display:none}}
</style>
