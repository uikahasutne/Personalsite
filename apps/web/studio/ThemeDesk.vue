<script setup lang="ts">
import { computed, nextTick, onActivated, onMounted, onUnmounted, ref, watch } from 'vue';
import { wallpaperPool } from './scenery';
import { signature, scenery, homeTools, labels, pages } from './edition';
import { defaults, parseTheme, presets, readAppearance, validSocial, type Social, themeKey, type Appearance } from './theme';

const message=ref('');
const conflict=ref(false);
const stored=ref({...defaults});
const draft=ref({...defaults});
const previous=ref<Appearance|null>(null);
const undo=ref<Appearance[]>([]);
const mobile=ref(false);
const dark=ref(false);
const compare=ref(false);
const frame=ref<HTMLIFrameElement>();
const canvas=ref<HTMLElement>();
const width=ref(800);
let revision='';
let observer:ResizeObserver;
const dirty=computed(()=>JSON.stringify(draft.value)!==JSON.stringify(stored.value));
const schedule = computed(() => {
  const images = wallpaperPool(draft.value);
  return images.map((src,i) => ({
    name: presets.find(p=>p.src===src)?.name ?? scenery.local,
    start: String(i*24/images.length).padStart(2,'0')+':00',
  }));
});
const socialError = computed(()=>!draft.value.socials.every(validSocial));
const drag=ref<{kind:'nav'|'social';index:number}>();
function drop(kind:'nav'|'social',target:number){
  if(drag.value?.kind!==kind)return;
  const from=drag.value.index;
  if(kind==='social')edit({socials:moved(draft.value.socials,from,target-from)});
  else edit({order:moved(draft.value.order,from,target-from)});
  drag.value=undefined;
}
function moved<T>(items:T[], index:number, step:number) {
  const result = items.slice();
  result.splice(index+step,0,...result.splice(index,1));
  return result;
}
function updateSocial(index:number, patch:Partial<Social>) {
  edit({socials:draft.value.socials.map((item,i)=>i===index?{...item,...patch}:item)});
}
const viewport=computed(()=>mobile.value?[390,844] as const:[1366,824] as const);
const scale=computed(()=>Math.min(width.value/viewport.value[0], mobile.value ? 0.65 : 1));
function refresh(){
  try{
    const entry=readAppearance();
    revision=entry?.revision??'';
    previous.value=entry?.previous??null;
    stored.value=entry?.theme??{...defaults};
    draft.value={...stored.value};
    conflict.value=false;
    compare.value=false;
    undo.value=[];
    message.value='';
  }catch{message.value='本机配置无法读取，请先导出草稿。'}
}
refresh();
function preview(){
  const theme=compare.value?stored.value:draft.value;
  // The embedded preview needs plain data, including the nested link objects.
  const snapshot = {
    ...theme,
    order: [...theme.order], extras:[...theme.extras],
    socials: theme.socials.filter(validSocial).map(item => ({...item})),
    name: theme.name.trim() || defaults.name,
  };
  frame.value?.contentWindow?.postMessage({type:'studio-preview',theme:snapshot,dark:dark.value},location.origin);
}
watch([draft,dark,compare],preview,{deep:true,flush:'post'});
onActivated(preview);
function apply(next:Appearance){
  if(JSON.stringify(next)===JSON.stringify(draft.value))return;
  if(undo.value.length>=32)undo.value.shift();
  undo.value.push(draft.value);
  draft.value=next;
  message.value='';
  compare.value=false;
}
function edit(patch:Partial<Appearance>){apply({...draft.value,...patch})}
function revert(){
  const last=undo.value.pop();
  if(last)draft.value=last;
  compare.value=false;
  message.value='';
}
function sync(event:StorageEvent){
  if(event.key!==themeKey && event.key!==null)return;
  if(dirty.value)conflict.value=true;
  else refresh();
}
function ready(event:MessageEvent){
  if(event.origin===location.origin && event.source===frame.value?.contentWindow &&
    event.data?.type==='studio-preview-ready')preview();
}
function protect(event:BeforeUnloadEvent){
  if(dirty.value){event.preventDefault();event.returnValue=true}
}
onMounted(()=>{
  observer=new ResizeObserver(([entry])=>{if(entry?.contentRect.width)width.value=entry.contentRect.width});
  observer.observe(canvas.value!);
  window.addEventListener('storage',sync);
  window.addEventListener('message',ready);
  window.addEventListener('beforeunload',protect);
});
onUnmounted(()=>{
  observer.disconnect();
  window.removeEventListener('storage',sync);
  window.removeEventListener('message',ready);
  window.removeEventListener('beforeunload',protect);
});
async function save(){
  try{
    const theme=parseTheme(draft.value);
    const commit=()=>{
      if((readAppearance()?.revision??'')!==revision){conflict.value=true;return}
      localStorage.setItem(themeKey,JSON.stringify({revision:crypto.randomUUID(),theme,previous:stored.value}));
      refresh();
      message.value='已应用到本机博客预览';
    };
    if(navigator.locks)await navigator.locks.request(themeKey,commit);
    else commit();
  }catch{message.value='无法应用，请检查署名和浏览器存储空间。'}
}
async function load(event:Event,photo:boolean){
  const input=event.target as HTMLInputElement;
  const file=input.files?.[0];
  input.value='';
  if(!file)return;
  try{
    if(file.size>(photo?1048576:1500000))throw Error('文件过大');
    let theme:Appearance;
    if(photo){
      const reader=new FileReader();
      const image=await new Promise<string>((resolve,reject)=>{
        reader.onload=()=>resolve(String(reader.result));
        reader.onerror=reject;
        reader.readAsDataURL(file);
      });
      theme=parseTheme({...draft.value,image,x:50,y:50,mobileX:50,mobileY:50});
    }else theme=parseTheme(JSON.parse(await file.text()));
    const img=new Image();
    img.src=theme.image;
    await img.decode();
    apply(theme);
    await nextTick();
    message.value='已载入草稿，尚未应用';
  }catch{message.value=photo?'请选择 1 MB 以内的 PNG、JPEG 或 WebP 图片。':'配置格式或图片无效，已保留当前草稿。'}
}
function download(){
  const link=document.createElement('a');
  link.href=URL.createObjectURL(new Blob([JSON.stringify(draft.value,null,2)],{type:'application/json'}));
  link.download='blog-theme.json';
  link.click();
  setTimeout(()=>URL.revokeObjectURL(link.href),1000);
}
</script>
<template>
  <div class="editor">
    <div class="head">
      <h1>主题与壁纸</h1>
      <span>{{ dirty?'草稿未应用':'已与本机同步' }}</span>
      <button :disabled="!undo.length" @click="revert">撤销</button>
      <button :disabled="!dirty" @click="refresh">取消</button>
      <button class="primary" :disabled="!dirty||conflict||socialError||!draft.name.trim()" @click="save">应用到本机</button>
    </div>
    <p v-if="conflict" role="alert">其他标签页已更新主题。可先导出当前草稿，再 <button @click="refresh">载入最新配置</button></p>
    <p v-else-if="message" role="status">{{ message }}</p>
    <div class="layout">
      <section>
        <div class="controls">
          <button :aria-pressed="!mobile" @click="mobile=false">桌面</button>
          <button :aria-pressed="mobile" @click="mobile=true">手机</button>
          <button :aria-pressed="dark" @click="dark=!dark">{{ dark?'深色':'浅色' }}</button>
          <button :aria-pressed="compare" :disabled="!dirty" @click="compare=!compare">{{ compare?'查看草稿':'对比原样' }}</button>
        </div>
        <div class="stage">
          <div ref="canvas" class="canvas">
            <div class="screen" :style="{width:viewport[0]*scale+'px',height:viewport[1]*scale+'px'}">
              <iframe
                ref="frame" title="首页实时预览" src="/d?studioPreview=1" tabindex="-1" inert
                :width="viewport[0]" :height="viewport[1]" :style="{transform:'scale('+scale+')'}" @load="preview"
              />
            </div>
          </div>
        </div>
        <div class="caption">
          <span>{{ compare?'已应用配置':'实时预览' }} · {{ viewport.join(' × ') }}</span>
          <a href="/d" target="_blank">打开已应用的首页 ↗</a>
        </div>
        <p>更改只保存在此浏览器。导出的配置包含自选图片。</p>
      </section>
      <aside>
        <h2>背景图片</h2>
        <div class="presets">
          <button
            v-for="item in presets" :key="item.src" :aria-pressed="draft.image===item.src"
            @click="edit({image:item.src,x:item.x,mobileX:item.x,y:50,mobileY:50})"
          >
            <img :src="item.src" alt="" />{{ item.name }}
          </button>
        </div>
        <label class="file">选择本地图片<input type="file" accept="image/jpeg,image/png,image/webp" @change="load($event,true)" /></label>
        <small>{{ draft.image.startsWith('data:')?'已选择本机图片 · ':'' }}PNG、JPEG、WebP · 最大 1 MB</small>
        <label class="night">{{ scenery.mode }}
          <select :value="draft.rotation" @change="edit({rotation:($event.target as HTMLSelectElement).value})">
            <option v-for="(text,key) in scenery.modes" :key="key" :value="key">{{ text }}</option>
          </select>
        </label>
        <fieldset v-if="draft.rotation!=='fixed'" class="pool">
          <legend>{{ scenery.pool }}</legend>
          <div class="options">
            <label v-for="item in presets" :key="item.src">
              <input
                type="checkbox" :disabled="draft.image===item.src"
                :checked="draft.image===item.src||draft.extras.includes(item.src)"
                @change="edit({extras:draft.extras.includes(item.src)?draft.extras.filter(src=>src!==item.src):[...draft.extras,item.src]})"
              />{{ item.name }}
            </label>
          </div>
          <small>{{ scenery.poolHint }}</small>
          <small v-if="schedule.length===1" role="status">{{ scenery.single }}</small>
          <template v-else-if="draft.rotation==='clock'">
            <small>{{ scenery.schedule }}</small>
            <div v-for="slot in schedule" :key="slot.start" class="time-slot">
              <time>{{ slot.start }}</time>{{ slot.name }}
            </div>
          </template>
          <label v-if="draft.rotation==='cycle'" class="night">{{ scenery.interval }}
            <select :value="draft.interval" @change="edit({interval:Number(($event.target as HTMLSelectElement).value)})">
              <option v-for="n in [10,30,60,300]" :key="n" :value="n">{{ n }} {{ scenery.seconds }}</option>
            </select>
          </label>
        </fieldset>
        <label class="night">深色模式壁纸
          <select :value="draft.nightImage" @change="edit({nightImage:($event.target as HTMLSelectElement).value});dark=true">
            <option value="">沿用主壁纸</option>
            <option v-for="item in presets" :key="item.src" :value="item.src">{{ item.name }}</option>
          </select>
        </label>
        <label v-for="key in (['x','mobileX','y','mobileY','shade'] as const)" :key="key" class="range" :for="'focus-' + key">
          {{ signature.focus[key] }}
          <output>{{ draft[key] }}%</output>
          <input
            :id="'focus-' + key" type="range" min="0" :max="key==='shade'?80:100" :value="draft[key]"
            @input="edit({[key]:($event.target as HTMLInputElement).valueAsNumber});if(key!=='shade')mobile=key.startsWith('mobile')"
          />
        </label>
        <label class="night"><span>{{ scenery.color }}</span><input type="checkbox" :checked="draft.tint" @change="edit({tint:!draft.tint})" /></label>
        <label class="night">{{ scenery.season }}
          <select :value="draft.season" @change="edit({season:($event.target as HTMLSelectElement).value,particles:true})">
            <option v-for="(text,key) in scenery.seasons" :key="key" :value="key">{{ text }}</option>
          </select>
        </label>
        <h2>首页署名</h2>
        <label>昵称<input type="text" maxlength="36" :value="draft.name" @input="edit({name:($event.target as HTMLInputElement).value})" /></label>
        <label>简介<textarea :value="draft.intro" maxlength="100" rows="2" @input="edit({intro:($event.target as HTMLTextAreaElement).value})" /></label>
        <small>{{ signature.hint }}</small>
        <label class="night"><span>{{ scenery.quotes }}</span><input type="checkbox" :checked="draft.quotes" @change="edit({quotes:!draft.quotes})" /></label>
        <label v-if="draft.quotes">{{ scenery.list }}
          <textarea :value="draft.sentences" maxlength="600" rows="4" @input="edit({sentences:($event.target as HTMLTextAreaElement).value})" />
          <small>{{ scenery.hint }}</small>
        </label>
        <label class="night">{{ signature.font }}
          <select :value="draft.font" @change="edit({font:($event.target as HTMLSelectElement).value})">
            <option v-for="(text,key) in signature.fonts" :key="key" :value="key">{{ text }}</option>
          </select>
        </label>
        <label class="night">{{ signature.density }}
          <select :value="draft.density" @change="edit({density:($event.target as HTMLSelectElement).value})">
            <option v-for="(text,key) in signature.spacing" :key="key" :value="key">{{ text }}</option>
          </select>
        </label>
        <label class="night">{{ signature.frame }}
          <select :value="draft.frame" :disabled="!draft.avatar" @change="edit({frame:($event.target as HTMLSelectElement).value})">
            <option v-for="(text,key) in signature.frames" :key="key" :value="key">{{ text }}</option>
          </select>
        </label>
        <div class="options">
          <label><input type="checkbox" :checked="draft.avatar" @change="edit({avatar:!draft.avatar})" />显示头像</label>
          <label><input type="checkbox" :checked="draft.particles" @change="edit({particles:!draft.particles})" />飘浮粒子</label>
          <label><input type="checkbox" :checked="draft.sparkle" @change="edit({sparkle:!draft.sparkle})" />{{ signature.sparkle }}</label>
          <label><input type="checkbox" :checked="draft.entrance" @change="edit({entrance:!draft.entrance})" />首次访问时壁纸渐清</label>
        </div>
        <h2>{{ homeTools.social }}</h2>
        <div v-for="(item,i) in draft.socials" :key="i" class="social-edit">
          <div class="order-row" @dragover.prevent @drop.prevent="drop('social',i)">
            <span class="handle" title="拖动排序" draggable="true" @dragstart="drag={kind:'social',index:i}" @dragend="drag=undefined">⠿</span>
            <select :aria-label="homeTools.icon" :value="item.icon" @change="updateSocial(i,{icon:($event.target as HTMLSelectElement).value})">
              <option v-for="(text,key) in homeTools.icons" :key="key" :value="key">{{ text }}</option>
            </select>
            <button :aria-label="homeTools.up+item.label" :disabled="!i" @click="edit({socials:moved(draft.socials,i,-1)})">↑</button>
            <button :aria-label="homeTools.down+item.label" :disabled="i===draft.socials.length-1" @click="edit({socials:moved(draft.socials,i,1)})">↓</button>
            <button :aria-label="homeTools.remove+item.label" @click="edit({socials:draft.socials.filter((_,n)=>n!==i)})">{{ homeTools.remove }}</button>
          </div>
          <input type="text" :aria-label="homeTools.label" :placeholder="homeTools.label" maxlength="24" :value="item.label" @input="updateSocial(i,{label:($event.target as HTMLInputElement).value})" />
          <input type="text" :aria-label="homeTools.address" placeholder="https://" maxlength="512" :value="item.url" @input="updateSocial(i,{url:($event.target as HTMLInputElement).value})" />
          <label><input type="checkbox" :checked="item.newTab" @change="updateSocial(i,{newTab:!item.newTab})" />{{ homeTools.newTab }}</label>
          <p v-if="!validSocial(item)" role="alert">{{ homeTools.invalid }}</p>
        </div>
        <button :disabled="draft.socials.length>=5" @click="edit({socials:[...draft.socials,{icon:'link',label:'',url:'',newTab:true}]})">＋ {{ homeTools.add }}</button>
        <h2>{{ homeTools.nav }}</h2>
        <small>{{ homeTools.hint }}</small>
        <div v-for="(path,i) in draft.order" :key="path" class="order-row" @dragover.prevent @drop.prevent="drop('nav',i)">
          <span class="handle" title="拖动排序" draggable="true" @dragstart="drag={kind:'nav',index:i}" @dragend="drag=undefined">⠿</span>
          <span>{{ labels.coast[pages.indexOf(path)] }}</span>
          <button :aria-label="homeTools.up+labels.coast[pages.indexOf(path)]" :disabled="!i" @click="edit({order:moved(draft.order,i,-1)})">↑</button>
          <button :aria-label="homeTools.down+labels.coast[pages.indexOf(path)]" :disabled="i===draft.order.length-1" @click="edit({order:moved(draft.order,i,1)})">↓</button>
        </div>
        <div class="options">
          <label class="file">导入配置<input type="file" accept=".json" @change="load($event,false)" /></label>
          <button :disabled="socialError" @click="download">导出配置</button>
          <button :disabled="!previous" @click="previous&&apply(previous)">恢复上一版</button>
          <button @click="apply({...defaults})">恢复默认</button>
        </div>
      </aside>
    </div>
  </div>
</template>
<style scoped>
.editor{color:#223b33}
.head,.controls,.caption,.options{display:flex;align-items:center;gap:14px;flex-wrap:wrap}
.head{margin-bottom:22px}
h1{font-size:24px;margin:0}
.head span,.caption,p,small{font-size:13px;color:#63746e}
.head span{margin-right:auto}
button,.file{color:#286355;min-height:36px;font-weight:500}
.primary,.controls button[aria-pressed=true]{background:#286355;color:white;border-radius:7px;padding:0 15px}
.layout{display:grid;grid-template-columns:minmax(0,1fr) 278px;gap:3vw;align-items:start}
section{position:sticky;top:18px}
.controls{gap:4px;margin-bottom:12px}
.controls button{padding:0 13px}
.controls button:last-child{margin-left:auto}
.stage{padding:3%;background:#edf0ed;border-radius:12px}
.screen{overflow:hidden;border-radius:8px;margin:auto;box-shadow:0 5px 19px #182c251f}
iframe{border:0;transform-origin:top left;pointer-events:none}
.caption{justify-content:space-between;margin-top:13px}
aside{font-size:13px}
h2{font-size:16px;margin:0 0 14px}
h2:not(:first-child),.options:last-child{margin-top:22px;border-top:1px solid #dde5df;padding-top:18px}
.presets{display:grid;grid-template-columns:repeat(3,1fr);gap:10px}
img{display:block;width:100%;aspect-ratio:1.3;object-fit:cover;border-radius:6px;margin-bottom:5px}
[aria-pressed=true] img{outline:2px solid #286355;outline-offset:2px}
label,small{display:block}
.file{cursor:pointer;display:flex;align-items:center;position:relative}
.file:focus-within{outline:2px solid #286355}
input[type=file]{position:absolute;inset:0;opacity:0;width:100%;cursor:pointer}
.range{margin-top:13px}
.night{display:flex;align-items:center;justify-content:space-between;margin-top:16px}
.pool{margin:14px 0;padding:10px 12px;border:1px solid #cfdad4;border-radius:8px;min-width:0}
.time-slot{display:flex;gap:18px;margin-top:6px;font-variant-numeric:tabular-nums}
.pool small{margin-top:8px;line-height:1.65}
.social-edit{margin:12px 0;padding-bottom:12px;border-bottom:1px solid #dde5df}
.social-edit [role=alert]{color:#a43c27}
.order-row{display:flex;gap:6px;align-items:center}
.order-row>:nth-child(2){margin-right:auto}
.handle{font-size:20px;color:#607c70;cursor:grab;padding:2px 5px;user-select:none}
.order-row:hover{background:#eff5f0}
.order-row button{min-width:36px;font-size:15px}
.order-row select,.night select{border:1px solid #cfdad4;border-radius:6px;background:white;padding:5px}
output{float:right;font-variant-numeric:tabular-nums}
input{accent-color:#286355}
input[type=range]{width:100%;margin:6px 0 0}
input[type=text],textarea{display:block;width:100%;border-radius:6px;padding:8px 10px;border:1px solid #cfdad4;margin:6px 0 14px;resize:vertical}
.options{gap:4px 20px}
[role]{color:#286355;background:#eff5f0;padding:10px 15px}
@media(max-width:1100px){.layout{grid-template-columns:minmax(0,1fr) 236px}}
@media(max-width:940px){.layout{display:block}section{position:static;margin-bottom:28px}.presets{max-width:400px}}
@media(max-width:560px){.head span{margin:0;width:100%}.head{gap:6px 18px}.controls button,.controls button[aria-pressed=true]{padding:0 8px}.controls{font-size:13px}.caption{gap:6px}}
</style>
