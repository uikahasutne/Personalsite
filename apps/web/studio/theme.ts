import { ref, onUnmounted } from 'vue';
import { author, signature } from './edition';

export const themeKey = 'studio.appearance.v1';
export const presets = [
  { name:'海湾', src:'/hill.png', x:60 },
  { name:'窗边', src:'/desk.png', x:53 },
  { name:'车站', src:'/train.png', x:68 },
];
export const defaults = {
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
  return {name,intro,image,x,y,mobileX,mobileY,font,density,frame,sparkle,shade,particles,avatar,entrance,nightImage};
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
