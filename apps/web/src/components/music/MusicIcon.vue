<script setup lang="ts">
import { musicIconShapes, type MusicIconName } from './music-icons';

withDefaults(defineProps<{ name: MusicIconName; size?: number }>(), { size: 20 });
</script>

<template>
  <svg
    class="music-icon shrink-0"
    :width="size"
    :height="size"
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    stroke-width="1.7"
    stroke-linecap="round"
    stroke-linejoin="round"
    aria-hidden="true"
    focusable="false"
  >
    <path v-for="(d, index) in musicIconShapes[name]" :key="index" :d="d" />
  </svg>
</template>
