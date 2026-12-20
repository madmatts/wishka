<script setup lang="ts">
import { ref } from 'vue'
import { useI18n } from 'vue-i18n'

import BaseDialog from '@/components/ui/BaseDialog.vue'
import TextField from '@/components/ui/TextField.vue'

/** New circle / rename circle (design P4 circle-rename): one name field. */
const props = defineProps<{
  title: string
  submitLabel: string
  initial?: string
  busy?: boolean
}>()
const emit = defineEmits<{ close: []; submit: [name: string] }>()

const MAX = 60
const { t } = useI18n()
const name = ref(props.initial ?? '')
const error = ref<string | null>(null)

function submit(): void {
  const value = name.value.trim()
  if (!value) {
    error.value = t('circles.form.nameRequired')
    return
  }
  error.value = null
  emit('submit', value)
}

/** Lets the parent show a server-side validation error on the field. */
defineExpose({ setError: (message: string) => (error.value = message) })
</script>

<template>
  <BaseDialog :title="title" @close="emit('close')">
    <form class="flex flex-col gap-4" novalidate @submit.prevent="submit">
      <TextField
        id="circle-name"
        v-model="name"
        :maxlength="MAX"
        :label="t('circles.form.name')"
        :hint="t('circles.form.nameHint')"
        :error="error ?? undefined"
      />
      <div class="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
        <button type="button" class="btn btn-ghost" @click="emit('close')">
          {{ t('common.cancel') }}
        </button>
        <button type="submit" class="btn btn-primary" :disabled="busy">{{ submitLabel }}</button>
      </div>
    </form>
  </BaseDialog>
</template>
