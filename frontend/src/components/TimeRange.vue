<script setup lang="ts">
const start = defineModel<string>('start', { required: true })
const end = defineModel<string>('end', { required: true })
</script>

<template>
  <label class="compact-field"><span>开始</span><input v-model="start" type="datetime-local" required /></label>
  <label class="compact-field"><span>结束</span><input v-model="end" type="datetime-local" required /></label>
</template>
