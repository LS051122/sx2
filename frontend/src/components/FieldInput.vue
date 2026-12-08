<script setup lang="ts">
import { computed } from 'vue'
import type { Field, Option } from '../views/resources'

const props = defineProps<{ field: Field; options?: Option[]; disabled?: boolean }>()
const model = defineModel<unknown>()
const textValue = computed({
  get: () => typeof model.value === 'string' || typeof model.value === 'number' ? model.value : '',
  set: value => { model.value = value },
})
const choices = computed(() => {
  const items = props.options ?? props.field.options ?? []
  const current = Array.isArray(model.value) ? model.value : [model.value]
  const missing = current.filter(value => (typeof value === 'string' || typeof value === 'number') && value !== ''
    && !items.some(option => option.value === value))
  return [...items, ...missing.map(value => ({ value, label: String(value) }))]
})
</script>

<template>
  <el-select v-if="field.type === 'select' || field.type === 'boolean'" v-model="model" :aria-label="field.label"
    :placeholder="field.label" :multiple="field.multiple" :disabled="disabled" :clearable="field.type !== 'boolean'"
    popper-class="ds-select-popper" filterable collapse-tags collapse-tags-tooltip>
    <el-option v-for="option in choices" :key="String(option.value)" :label="option.label" :value="option.value" />
  </el-select>
  <textarea v-else-if="field.type === 'textarea'" v-model="textValue" :aria-label="field.label"
    :required="!field.optional" :maxlength="field.max" :disabled="disabled" rows="3" />
  <input v-else v-model="textValue" :aria-label="field.label" :type="field.type ?? 'text'" :step="field.step"
    :maxlength="field.type === 'number' ? undefined : field.max" :required="!field.optional" :disabled="disabled"
    :autocomplete="field.type === 'password' ? 'new-password' : undefined" />
</template>
