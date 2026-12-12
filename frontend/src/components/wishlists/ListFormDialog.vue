<script setup lang="ts">
import { ref, useTemplateRef } from 'vue'
import { useI18n } from 'vue-i18n'

import BaseDialog from '@/components/ui/BaseDialog.vue'
import type { WishlistRequest } from '@/types/api'
import ListForm from './ListForm.vue'
import type { ListDraft } from './listDraft'

/** The list form in a modal (design P3 listform desktop). Mobile uses the full-page form instead. */
const props = defineProps<{
  title: string
  submitLabel: string
  initial: ListDraft
  busy?: boolean
}>()
const emit = defineEmits<{ close: []; submit: [request: WishlistRequest] }>()

const { t } = useI18n()
const draft = ref<ListDraft>({ ...props.initial })
const form = useTemplateRef<InstanceType<typeof ListForm>>('form')

defineExpose({ applyApiError: (error: unknown) => form.value?.applyApiError(error) })
</script>

<template>
  <BaseDialog :title="title" @close="emit('close')">
    <ListForm ref="form" v-model="draft" id-prefix="dialog" @submit="(r) => emit('submit', r)">
      <template #actions>
        <div class="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
          <button type="button" class="btn btn-ghost" @click="emit('close')">
            {{ t('common.cancel') }}
          </button>
          <button type="submit" class="btn btn-primary" :disabled="busy">{{ submitLabel }}</button>
        </div>
      </template>
    </ListForm>
  </BaseDialog>
</template>
