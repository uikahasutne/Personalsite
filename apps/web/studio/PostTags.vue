<script setup lang="ts">
import { computed } from 'vue';
const props = defineProps<{ tags?: string[] }>();
const labels = computed(() => props.tags?.filter(tag => !tag.startsWith('笔记本:')));
</script>
<template>
  <div v-if="labels?.length" class="post-tags">
    <span>文章标签</span>
    <span v-for="tag in labels" :key="tag">#{{ tag }}</span>
  </div>
</template>
<style scoped>
.post-tags {display:flex;flex-wrap:wrap;align-items:baseline;gap:4px 14px;margin:12px 0 20px;font-size:14px;line-height:1.6;overflow-wrap:anywhere}
.post-tags span:first-child {opacity:.75}
</style>
