<script setup lang="ts">
import { ref, watch } from 'vue';
import AppIcon from './AppIcon.vue';

const props = withDefaults(defineProps<{ logo?: string }>(), { logo: '' });

const failed = ref(false);

watch(
  () => props.logo,
  () => {
    failed.value = false;
  },
);
</script>

<template>
  <span class="brand-mark" :class="{ 'brand-mark--logo': Boolean(logo) && !failed }" aria-hidden="true">
    <img
      v-if="logo && !failed"
      class="brand-logo"
      :src="logo"
      alt=""
      decoding="async"
      @error="failed = true"
    />
    <AppIcon v-else name="sparkles" :size="19" />
  </span>
</template>
