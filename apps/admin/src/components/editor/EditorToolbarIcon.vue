<script setup lang="ts">
defineProps<{ paths: readonly string[] }>()
</script>

<template>
  <svg
    class="toolbar-icon"
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    stroke-width="1.8"
    stroke-linecap="round"
    stroke-linejoin="round"
    aria-hidden="true"
    focusable="false"
  >
    <path v-for="(d, index) in paths" :key="index" :d="d" />
  </svg>
</template>

<style scoped>
.toolbar-icon {
  width: 1.125rem;
  height: 1.125rem;
  flex: none;
}
</style>
