<script setup lang="ts">
import { storeToRefs } from 'pinia';
import { computed } from 'vue';
import { useI18n } from '@/i18n';
import { usePreferencesStore } from '@/stores/preferences';
import AppIcon from './AppIcon.vue';

const { t } = useI18n();
const store = usePreferencesStore();
const { resolvedMotion, siteMotionEnabled } = storeToRefs(store);
const motionOn = computed(() => resolvedMotion.value === 'on');
const hint = computed(() =>
  siteMotionEnabled.value ? t('controls.motion.hint') : t('controls.motion.siteOff'),
);
</script>

<template>
  <button
    type="button"
    class="switch-button"
    role="switch"
    :aria-checked="motionOn"
    :aria-label="t('controls.motion.label')"
    :title="hint"
    :disabled="!siteMotionEnabled"
    @click="store.toggleMotion()"
  >
    <AppIcon name="sparkles" :size="18" />
    <span class="segmented-label">{{ t('controls.motion.label') }}</span>
    <span class="switch-track" aria-hidden="true">
      <span class="switch-knob"></span>
    </span>
  </button>
</template>
