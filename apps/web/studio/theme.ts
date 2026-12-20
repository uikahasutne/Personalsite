import { ref, onUnmounted } from 'vue';
import { author, signature, pages, homeTools, scenery } from './edition';

export const themeKey = 'studio.appearance.v1';
export const presets = [
  { name:'海湾', src:'/hill.png', x:60 },
  { name:'窗边', src:'/desk.png', x:53 },
  { name:'车站', src:'/train.png', x:68 },
];
export type Social = {label:string; url:string; icon:string; newTab:boolean};
export function validSocial(item:Social) {
  if(!item || typeof item.label!=='string' || !item.label.trim() || item.label.length>24 ||
    typeof item.newTab!=='boolean' || !Object.keys(homeTools.icons).includes(item.icon) ||
    typeof item.url!=='string' || item.url.length>512 || /[\s\\]/.test(item.url))return false;
  if(/^mailto:[^@?]+@[^@?]+$/i.test(item.url))return true;
  try {
    const target=new URL(item.url,location.origin);
    return item.url.startsWith('/') ? target.origin===location.origin : /^https?:\/\//i.test(item.url);
  } catch { return false; }
}
const sceneryDefaults = {
  rotation:'fixed', extras:[] as string[], interval:30, season:'default',
  tint:false, quotes:false, sentences:scenery.samples,
};
export const defaults = {
  ...sceneryDefaults,
  order:pages.slice(1,-1),
  socials:[{label:'GitHub',url:author.github,icon:'github',newTab:false}] as Social[],
  name:author.name, intro:author.intro, image:'/hill.png', x:60, y:50, mobileX:60,
  mobileY:50, font:'classic', density:'normal', frame:'white', sparkle:true,
  shade:7, particles:true, avatar:true, entrance:true, nightImage:'',
};
export type Appearance = typeof defaults;
export function parseTheme(value:unknown): Appearance {
  if (!value || typeof value !== 'object') throw Error('格式不正确');
  const t=value as Appearance;
  if (typeof t.name!=='string' || !t.name.trim() || t.name.length>36 ||
    typeof t.intro!=='string' || t.intro.length>100 || typeof t.avatar!=='boolean' ||
    typeof t.particles!=='boolean' || ![t.x,t.y,t.mobileX,t.shade].every(n=>Number.isInteger(n)&&n>=0&&n<=100) ||
    t.shade>80 || typeof t.image!=='string' || t.image.length>1450000 ||
    !(presets.some(p=>p.src===t.image)||/^data:image\/(png|jpeg|webp);base64,[a-zA-Z0-9+/]+=*$/.test(t.image)))
    throw Error('请检查图片、署名与焦点范围');
  const { name,intro,image,x,y,mobileX,shade,particles,avatar }=t;
  const entrance=t.entrance??true;
  const nightImage=t.nightImage??'';
  if(typeof entrance!=='boolean' || (nightImage!==''&&!presets.some(p=>p.src===nightImage)))throw Error('夜间壁纸或入场设置无效');
  const {mobileY=y, font='classic', density='normal', frame='white', sparkle=true}=t;
  if(!Number.isInteger(mobileY)||mobileY<0||mobileY>100||typeof sparkle!=='boolean'||
    !Object.keys(signature.fonts).includes(font)||!Object.keys(signature.spacing).includes(density)||
    !Object.keys(signature.frames).includes(frame))throw Error('请检查手机焦点和署名样式');
  const {order=defaults.order,socials=defaults.socials}=t;
  if(!Array.isArray(order)||order.length!==defaults.order.length||!defaults.order.every(path=>order.includes(path))||
     !Array.isArray(socials)||socials.length>5||!socials.every(validSocial))throw Error('请检查栏目和社交入口');
  const { rotation='fixed', extras=[], interval=30, season='default', tint=false,
    quotes=false, sentences=scenery.samples }=t;
  if(!Object.keys(scenery.modes).includes(rotation)||!Object.keys(scenery.seasons).includes(season)||
    !Array.isArray(extras)||extras.length>presets.length||new Set(extras).size!==extras.length||
    !extras.every(src=>presets.some(item=>item.src===src))||![10,30,60,300].includes(interval)||
    typeof tint!=='boolean'||typeof quotes!=='boolean'||typeof sentences!=='string'||sentences.length>600)
    throw Error('请检查壁纸、粒子和一言设置');
  return {rotation,extras,interval,season,tint,quotes,sentences,order,socials,name,intro,image,x,y,mobileX,mobileY,font,density,frame,sparkle,shade,particles,avatar,entrance,nightImage};
}
export function readAppearance(){
  const raw=localStorage.getItem(themeKey);
  if(!raw)return null;
  const {revision,theme,previous}=JSON.parse(raw);
  if(typeof revision!=='string')throw Error('缺少版本');
  return {revision,theme:parseTheme(theme),previous:previous?parseTheme(previous):null};
}
export function useAppearance(setDark:(dark:boolean)=>void){
  const appearance=ref<Appearance|null>(null);
  const embedded=window.parent!==window && new URLSearchParams(location.search).has('studioPreview');
  function refresh(){
    try { appearance.value=readAppearance()?.theme??null; } catch { appearance.value=null; }
  }
  function sync(event:StorageEvent){
    if(!embedded && (event.key===themeKey||event.key===null))refresh();
  }
  function receive(event:MessageEvent){
    if(!embedded||event.source!==window.parent||event.origin!==location.origin||event.data?.type!=='studio-preview')return;
    try { appearance.value=parseTheme(event.data.theme); } catch { return; }
    setDark(Boolean(event.data.dark));
  }
  refresh();
  window.addEventListener('storage',sync);
  window.addEventListener('message',receive);
  if(embedded)window.parent.postMessage({type:'studio-preview-ready'},location.origin);
  onUnmounted(()=>{
    window.removeEventListener('storage',sync);
    window.removeEventListener('message',receive);
  });
  return appearance;
}
