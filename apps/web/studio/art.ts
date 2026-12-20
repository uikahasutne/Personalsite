import { onMounted, onUnmounted, shallowRef } from 'vue';
import { isValidMediaUrl } from '../src/lib/settings';
import { coverFor, type Post } from './edition';

export type Art = { layout:'split'|'wide'|'plain'; image:string; x:number; y:number };
export type Asset = { id:string; name:string; src:string; thumb:string; folder:string; tags:string; license:string; width:number; height:number };
export const original: Art = {layout:'split',image:'',x:50,y:50};
const assets = shallowRef<Asset[]>([]);
const rules = shallowRef<Record<string,Art>>({});
const revision = 'studio.art.revision';
const storageKey = 'studio.article.art.v1';
export function postKey(mode:string, slug:string) {
  return (mode==='api'?'api:':'demo:') + slug;
}
export function saveRule(key:string, art:Art|null) {
  const next = {...JSON.parse(localStorage.getItem(storageKey) || '{}')};
  if (art) next[key] = {...art};
  else delete next[key];
  localStorage.setItem(storageKey,JSON.stringify(next));
  rules.value = next;
}
function database() {
  return new Promise<IDBDatabase>((resolve,reject)=>{
    const request=indexedDB.open('studio.art',1);
    request.onupgradeneeded=()=>request.result.createObjectStore('assets',{keyPath:'id'});
    request.onsuccess=()=>resolve(request.result);
    request.onerror=()=>reject(request.error);
  });
}
async function change<T>(action:(store:IDBObjectStore)=>IDBRequest<T>, write=false) {
  const db=await database();
  try {
    return await new Promise<T>((resolve,reject)=>{
      const tx=db.transaction('assets',write?'readwrite':'readonly');
      const request=action(tx.objectStore('assets'));
      tx.oncomplete=()=>resolve(request.result);
      tx.onabort=()=>reject(tx.error);
    });
  } finally { db.close(); }
}
export function references(id:string) {
  return Object.entries(rules.value).filter(([,art])=>art.image===id).map(([key])=>key);
}
export async function storeAsset(asset:Asset, remove=false) {
  if(remove && references(asset.id).length) throw Error();
  if(remove) await change(store=>store.delete(asset.id),true);
  else await change(store=>store.put({...asset}),true);
  assets.value=await change(store=>store.getAll());
  localStorage.setItem(revision,crypto.randomUUID());
}
export async function prepare(file:File):Promise<Asset> {
  if(!['image/jpeg','image/png','image/webp'].includes(file.type)||file.size>12*1024*1024) throw Error();
  const image=await createImageBitmap(file);
  function resize(limit:number) {
    const ratio=Math.min(1,limit/Math.max(image.width,image.height));
    const canvas=document.createElement('canvas');
    canvas.width=Math.max(1,Math.round(image.width*ratio));
    canvas.height=Math.max(1,Math.round(image.height*ratio));
    canvas.getContext('2d')!.drawImage(image,0,0,canvas.width,canvas.height);
    return canvas.toDataURL('image/webp',.88);
  }
  try {
    return {id:crypto.randomUUID(),name:file.name,src:resize(2000),thumb:resize(480),
      width:image.width,height:image.height,folder:'',tags:'',license:''};
  } finally { image.close(); }
}
export function source(art:Art, fallback:string, small=false) {
  if(!art.image) return fallback;
  if(art.image==='none') return '';
  if(isValidMediaUrl(art.image)||['/hill.png','/desk.png','/train.png'].includes(art.image)||/^https:\/\//i.test(art.image))return art.image;
  const asset=assets.value.find(item=>item.id===art.image);
  return (small?asset?.thumb:asset?.src) ?? fallback;
}
export function useArt() {
  const unavailable=shallowRef(false);
  async function refresh() {
    try {
      rules.value=JSON.parse(localStorage.getItem(storageKey)||'{}');
      assets.value=await change(store=>store.getAll());
      unavailable.value=false;
    } catch { unavailable.value=true; }
  }
  function sync(event:StorageEvent) {
    if(!event.key||event.key===revision||event.key===storageKey)void refresh();
  }
  onMounted(()=>{void refresh();window.addEventListener('storage',sync)});
  onUnmounted(()=>window.removeEventListener('storage',sync));
  return {assets,rules,unavailable};
}
export function artFor(post:Post,mode:string) {
  return rules.value[postKey(mode,post.slug)] ?? rules.value[postKey(mode,'category:'+post.category)] ?? original;
}
export function artCover(post:Post,mode:string,small=false) {
  return source(artFor(post,mode),coverFor(post,mode)??'',small);
}
export function crop(art:Art) { return art.x+'% '+art.y+'%'; }
