import { site, preview } from './site';
import { ref, watch } from 'vue';

function preference(name: string, min: number, max: number, initial: number) {
  const key = 'studio.reading.' + name;
  const setting = ref(initial);
  try {
    const value = Number(localStorage.getItem(key));
    if (!preview && value >= min && value <= max) setting.value = value;
  } catch {
    // Use the default when storage is unavailable.
  }
  watch(setting, next => {
    if (preview) return;
    try {
      localStorage.setItem(key, String(next));
    } catch {
      // The control still applies to the current page.
    }
  });
  return setting;
}

export function useReadingPreferences() {
  const config=site.value?.studio;
  const prefs = {
    size: preference('size', 15, 23, config?.size ?? 18),
    leading: preference('leading', 1.5, 2.4, (config?.leading ?? 195)/100),
    measure: preference('width', 560, 900, config?.width ?? 730),
  };
  if (preview) watch(site, value=>{
    if (!value) return;
    prefs.size.value=value.studio.size;
    prefs.measure.value=value.studio.width;
    prefs.leading.value=value.studio.leading/100;
  });
  return prefs;
}
