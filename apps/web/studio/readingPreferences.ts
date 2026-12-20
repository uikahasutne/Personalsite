import { ref, watch } from 'vue';

function preference(name: string, min: number, max: number, initial: number) {
  const key = 'studio.reading.' + name;
  const setting = ref(initial);
  try {
    const value = Number(localStorage.getItem(key));
    if (value >= min && value <= max) setting.value = value;
  } catch {
    // Use the default when storage is unavailable.
  }
  watch(setting, next => {
    try {
      localStorage.setItem(key, String(next));
    } catch {
      // The control still applies to the current page.
    }
  });
  return setting;
}

export function useReadingPreferences() {
  return {
    size: preference('size', 15, 23, 18),
    leading: preference('leading', 1.5, 2.4, 1.95),
    measure: preference('width', 560, 900, 730),
  };
}
