import { shallowRef } from 'vue';
import { sanitizeSiteSettings, type SiteSettings } from '../src/lib/settings';
import { getSettings } from '../src/api/settings';

export const site = shallowRef<SiteSettings>();
export const imageSizes = new Map<string,[number,number]>();
const coverImages = new Map<string,string>();
export function coverImage(url:string) {
  return coverImages.get(url) ?? url;
}
export const preview = import.meta.env.DEV && window.parent !== window &&
  new URLSearchParams(location.search).has('settingsPreview');

async function readSnapshot() {
  const data = document.getElementById('site-snapshot')?.textContent;
  if (data) return JSON.parse(data);
  const response = await fetch('/site-settings.json',{signal:AbortSignal.timeout(5000)});
  if (!response.ok) throw Error('站点设置暂不可用');
  return response.json();
}
async function snapshot() {
  const {settings,media,thumbnails,dimensions,covers}=await readSnapshot();
  for (const [original,url] of Object.entries(covers ?? {})) {
    if (typeof url==='string' && /^\/site-media\/[0-9a-f]{32}-cover\.webp$/.test(url)) coverImages.set(original,url);
  }
  for (const [url,size] of Object.entries(dimensions ?? {})) {
    if (Array.isArray(size) && size.length === 2 && size.every(x => Number.isSafeInteger(x) && x > 0)) {
      imageSizes.set(url,[size[0],size[1]]);
    }
  }
  const config=sanitizeSiteSettings(settings);
  function image(path:string) {
    const url=media[path];
    return typeof url==='string' && /^\/site-media\/[0-9a-f]{32}\.(jpg|png)$/.test(url) ? url : '';
  }
  function smallImage(path:string) {
    const url=thumbnails?.[path];
    return typeof url==='string' && /^\/site-media\/[0-9a-f]{32}-avatar\.webp$/.test(url) ? url : image(path);
  }
  config.logo=smallImage(config.logo);
  config.avatar=smallImage(config.avatar);
  config.backgrounds=Object.fromEntries(Object.entries(config.backgrounds).map(([key,path])=>[key,image(path)]));
  return config;
}

export async function loadSite() {
  if (preview) {
    const admin = new URL(location.origin);
    admin.port = '5174';
    window.addEventListener('message', event => {
      if (event.origin === admin.origin && event.source === parent && event.data?.type === 'settings-preview') {
        site.value = sanitizeSiteSettings(event.data.value);
      }
    });
    parent.postMessage({type:'settings-ready'},admin.origin);
  }
  try {
    const saved = import.meta.env.MODE === 'static-preview'
      ? await snapshot()
      : await getSettings({signal:AbortSignal.timeout(3500)});
    if (!site.value) site.value = saved;
  } catch {
    // Keep the bundled appearance available if the public API is offline.
  }
}
