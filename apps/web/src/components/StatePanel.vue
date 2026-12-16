<script setup lang="ts">
import AppIcon from './AppIcon.vue';
import type { IconName } from './icon-data';

withDefaults(
  defineProps<{
    tone?: 'empty' | 'error' | 'info';
    icon?: IconName;
    title: string;
    description?: string;
    retryLabel?: string;
    compact?: boolean;
  }>(),
  {
    tone: 'empty',
    icon: 'alert-circle',
    description: '',
    retryLabel: '',
    compact: false,
  },
);

const emit = defineEmits<{ retry: [] }>();
</script>

<template>
  <div
    class="state-panel"
    :class="[`state-panel--${tone}`, { 'state-panel--compact': compact }]"
    role="status"
  >
    <span class="state-panel-icon" aria-hidden="true">
      <AppIcon :name="icon" :size="compact ? 18 : 22" />
    </span>
    <div class="state-panel-copy">
      <p class="state-panel-title">{{ title }}</p>
      <p v-if="description" class="state-panel-description">{{ description }}</p>
    </div>
    <div v-if="$slots.default || retryLabel" class="state-panel-actions">
      <button
        v-if="retryLabel"
        type="button"
        class="btn btn-secondary btn-compact"
        @click="emit('retry')"
      >
        <AppIcon name="refresh" :size="16" />
        <span>{{ retryLabel }}</span>
      </button>
      <slot />
    </div>
  </div>
</template>
