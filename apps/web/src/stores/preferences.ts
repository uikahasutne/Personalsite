import { defineStore } from 'pinia';
import { computed, ref } from 'vue';

export type ThemePreference = 'light' | 'dark' | 'system';
export type MotionPreference = 'on' | 'off';
export type ResolvedTheme = 'light' | 'dark';

export const THEME_STORAGE_KEY = 'personalsite:theme';
export const MOTION_STORAGE_KEY = 'personalsite:motion';

function isThemePreference(value: string | null): value is ThemePreference {
  return value === 'light' || value === 'dark' || value === 'system';
}

function isMotionPreference(value: string | null): value is MotionPreference {
  return value === 'on' || value === 'off';
}

function readStoredTheme(): ThemePreference {
  try {
    const stored = window.localStorage.getItem(THEME_STORAGE_KEY);
    return isThemePreference(stored) ? stored : 'system';
  } catch {
    return 'system';
  }
}

function readStoredMotion(): MotionPreference | null {
  try {
    const stored = window.localStorage.getItem(MOTION_STORAGE_KEY);
    return isMotionPreference(stored) ? stored : null;
  } catch {
    return null;
  }
}

function writeStorage(key: string, value: string): void {
  try {
    window.localStorage.setItem(key, value);
  } catch {
    // Storage can be unavailable (private mode or blocked); keep the in-memory state.
  }
}

export const usePreferencesStore = defineStore('preferences', () => {
  const systemDark = ref(false);
  const systemReducedMotion = ref(false);
  const themePreference = ref<ThemePreference>(readStoredTheme());
  const motionPreference = ref<MotionPreference | null>(readStoredMotion());
  // Site-level motion switch from public settings; false disables all motion.
  const siteMotionEnabled = ref(true);
  let initialized = false;

  const resolvedTheme = computed<ResolvedTheme>(() => {
    if (themePreference.value === 'system') {
      return systemDark.value ? 'dark' : 'light';
    }
    return themePreference.value;
  });

  // A site-wide motion switch can turn motion off; otherwise an explicit
  // on/off choice wins, and without a choice the system reduced-motion setting decides.
  const resolvedMotion = computed<MotionPreference>(() => {
    if (!siteMotionEnabled.value) return 'off';
    if (motionPreference.value !== null) return motionPreference.value;
    return systemReducedMotion.value ? 'off' : 'on';
  });

  function apply(): void {
    const root = document.documentElement;
    root.dataset.theme = resolvedTheme.value;
    root.dataset.motion = resolvedMotion.value;
  }

  function setTheme(next: ThemePreference): void {
    themePreference.value = next;
    writeStorage(THEME_STORAGE_KEY, next);
    apply();
  }

  function toggleMotion(): void {
    if (!siteMotionEnabled.value) return;
    const next: MotionPreference = resolvedMotion.value === 'on' ? 'off' : 'on';
    motionPreference.value = next;
    writeStorage(MOTION_STORAGE_KEY, next);
    apply();
  }

  function setSiteMotion(enabled: boolean): void {
    if (siteMotionEnabled.value === enabled) return;
    siteMotionEnabled.value = enabled;
    apply();
  }

  function init(): void {
    if (initialized) return;
    initialized = true;

    const darkQuery = window.matchMedia('(prefers-color-scheme: dark)');
    const reducedMotionQuery = window.matchMedia('(prefers-reduced-motion: reduce)');
    systemDark.value = darkQuery.matches;
    systemReducedMotion.value = reducedMotionQuery.matches;

    darkQuery.addEventListener('change', (event) => {
      systemDark.value = event.matches;
      apply();
    });
    reducedMotionQuery.addEventListener('change', (event) => {
      systemReducedMotion.value = event.matches;
      apply();
    });

    window.addEventListener('storage', (event) => {
      if (event.key === THEME_STORAGE_KEY) {
        themePreference.value = readStoredTheme();
        apply();
      } else if (event.key === MOTION_STORAGE_KEY) {
        motionPreference.value = readStoredMotion();
        apply();
      }
    });

    apply();
  }

  return {
    themePreference,
    motionPreference,
    siteMotionEnabled,
    resolvedTheme,
    resolvedMotion,
    setTheme,
    toggleMotion,
    setSiteMotion,
    init,
  };
});
