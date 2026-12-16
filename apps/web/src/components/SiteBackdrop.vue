<script setup lang="ts">
withDefaults(defineProps<{ quiet?: boolean; background?: string | null }>(), {
  quiet: false,
  background: null,
});
</script>

<template>
  <div class="site-backdrop" :class="{ 'is-quiet': quiet, 'has-page-image': Boolean(background) }" aria-hidden="true">
    <div
      v-if="background"
      class="site-page-image"
      :style="{ backgroundImage: `url(${background})` }"
    ></div>
    <div v-if="background" class="site-page-scrim"></div>
    <div class="site-orb site-orb-one"></div>
    <div class="site-orb site-orb-two"></div>
    <div class="site-orb site-orb-three"></div>
    <div class="site-texture"></div>
  </div>
</template>
