import { shallowRef } from 'vue';
import { sanitizeSiteSettings, type SiteSettings } from '../src/lib/settings';
import { getSettings } from '../src/api/settings';

export const site = shallowRef<SiteSettings>();
export const preview = import.meta.env.DEV && window.parent !== window &&
  new URLSearchParams(location.search).has('settingsPreview');

async function snapshot() {
  const response = await fetch('/site-settings.json',{signal:AbortSignal.timeout(5000)});
  if (!response.ok) throw Error('站点设置暂不可用');
  const {settings,media}=await response.json();
  const config=sanitizeSiteSettings(settings);
  function image(path:string) {
    const url=media[path];
    return typeof url==='string' && /^\/site-media\/[0-9a-f]{32}\.(jpg|png)$/.test(url) ? url : '';
  }
  config.logo=image(config.logo);
  config.avatar=image(config.avatar);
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
