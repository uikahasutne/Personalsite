<script setup lang="ts">
const size = defineModel<number>('size', { required: true });
const leading = defineModel<number>('leading', { required: true });
const measure = defineModel<number>('measure', { required: true });
</script>

<template>
  <div class="reading-settings">
    <label>字号 {{ size }}<input v-model.number="size" type="range" min="15" max="23" /></label>
    <label>行距 {{ leading }}<input v-model.number="leading" type="range" min="1.5" max="2.4" step=".05" /></label>
    <label>宽度 {{ measure }}<input v-model.number="measure" type="range" min="560" max="900" step="10" /></label>
  </div>
</template>

<style scoped>
.reading-settings {display:grid;gap:8px;padding-top:12px;color:var(--muted);font-size:14px}
label {display:grid;grid-template-columns:6em 1fr;align-items:center;gap:8px}
input {width:100%;min-width:0;accent-color:var(--accent)}
</style>
