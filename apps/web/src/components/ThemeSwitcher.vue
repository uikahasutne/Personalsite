<script setup lang="ts">
import { storeToRefs } from 'pinia';
import { useI18n, type MessageKey } from '@/i18n';
import { usePreferencesStore, type ThemePreference } from '@/stores/preferences';
import AppIcon from './AppIcon.vue';
import type { IconName } from './icon-data';

interface ThemeOption {
  value: ThemePreference;
  icon: IconName;
  labelKey: MessageKey;
}

const options: readonly ThemeOption[] = [
  { value: 'light', icon: 'sun', labelKey: 'controls.theme.light' },
  { value: 'dark', icon: 'moon', labelKey: 'controls.theme.dark' },
  { value: 'system', icon: 'system', labelKey: 'controls.theme.system' },
];

const { t } = useI18n();
const store = usePreferencesStore();
const { themePreference } = storeToRefs(store);
</script>

<template>
  <fieldset class="segmented">
    <legend class="sr-only">{{ t('controls.theme.legend') }}</legend>
    <label v-for="option in options" :key="option.value" class="segmented-option">
      <input
        class="segmented-input"
        type="radio"
        name="site-theme"
        :value="option.value"
        :checked="themePreference === option.value"
        @change="store.setTheme(option.value)"
      />
      <span class="segmented-face" :title="t(option.labelKey)">
        <AppIcon :name="option.icon" :size="18" />
        <span class="segmented-label">{{ t(option.labelKey) }}</span>
      </span>
    </label>
  </fieldset>
</template>
