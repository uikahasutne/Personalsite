<script setup lang="ts">
withDefaults(defineProps<{ size?: number }>(), { size: 32 })
</script>

<template>
  <svg
    class="brand-mark"
    :width="size"
    :height="size"
    viewBox="0 0 32 32"
    fill="none"
    aria-hidden="true"
    focusable="false"
  >
    <rect x="1" y="1" width="30" height="30" rx="9" fill="var(--accent)" />
    <path
      d="M16 6.5l2.3 6.9 6.9 2.3-6.9 2.3L16 25l-2.3-7-6.9-2.3 6.9-2.3L16 6.5z"
      fill="var(--on-accent)"
    />
  </svg>
</template>
