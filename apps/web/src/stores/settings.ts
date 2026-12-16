import { defineStore } from 'pinia';
import { computed, ref } from 'vue';
import { isAbortError } from '@/api/http';
import { getSettings } from '@/api/settings';
import type { SiteSettings } from '@/lib/settings';

export const useSettingsStore = defineStore('settings', () => {
  // Last valid server settings. `null` means the public endpoint has not
  // succeeded yet, so the site keeps its built-in design and copy.
  const settings = ref<SiteSettings | null>(null);
  const loaded = computed(() => settings.value !== null);

  let requestToken = 0;
  let controller: AbortController | null = null;

  async function load(): Promise<void> {
    const token = ++requestToken;
    controller?.abort();
    const nextController = new AbortController();
    controller = nextController;
    try {
      const next = await getSettings({ signal: nextController.signal });
      if (token !== requestToken || nextController.signal.aborted) return;
      settings.value = next;
    } catch (error) {
      if (token !== requestToken || isAbortError(error)) return;
      // Keep the last valid settings, or the built-in design when none loaded.
      // The next navigation (or a refresh) re-reads the settings.
    }
  }

  return { settings, loaded, load };
});
