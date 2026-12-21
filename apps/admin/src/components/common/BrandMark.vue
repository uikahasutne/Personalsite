<script setup lang="ts">
import mark from '../../../../web/studio/mark.svg?url'

withDefaults(defineProps<{ size?: number }>(), { size: 32 })
</script>

<template>
  <img :src="mark" :width="size" :height="size" alt="" />
</template>
