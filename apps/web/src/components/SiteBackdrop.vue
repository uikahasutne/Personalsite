<script setup lang="ts">
withDefaults(defineProps<{ quiet?: boolean }>(), { quiet: false });
</script>

<template>
  <div class="site-backdrop" :class="{ 'is-quiet': quiet }" aria-hidden="true">
    <div class="site-orb site-orb-one"></div>
    <div class="site-orb site-orb-two"></div>
    <div class="site-orb site-orb-three"></div>
    <div class="site-texture"></div>
  </div>
</template>
