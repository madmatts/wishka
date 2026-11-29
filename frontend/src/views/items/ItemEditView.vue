<script setup lang="ts">
import { ref, useTemplateRef, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'

import { itemsApi } from '@/api/items'
import { ApiError } from '@/api/problem'
import ItemForm from '@/components/items/ItemForm.vue'
import { draftFromItem, type ItemDraft } from '@/components/items/itemDraft'
import { useApiErrorToast } from '@/composables/useApiErrorToast'
import { useToastStore } from '@/stores/toast'
import type { ItemRequest } from '@/types/api'

/** Edit an item on mobile (design P2 item-edit); desktop edits right on the detail page. */
const props = defineProps<{ id: number }>()

const { t, locale } = useI18n()
const router = useRouter()
const toast = useToastStore()
const { showError } = useApiErrorToast()

const draft = ref<ItemDraft | null>(null)
const saving = ref(false)
const form = useTemplateRef<InstanceType<typeof ItemForm>>('form')

watch(
  () => props.id,
  async (id) => {
    try {
      draft.value = draftFromItem(await itemsApi.get(id), locale.value)
    } catch (error) {
      showError(error)
      if (error instanceof ApiError && error.status === 404) {
        await router.replace({ name: 'items' })
      }
    }
  },
  { immediate: true },
)

async function save(request: ItemRequest): Promise<void> {
  saving.value = true
  try {
    await itemsApi.update(props.id, request)
    toast.show('success', 'items.toast.saved')
    await router.push({ name: 'item', params: { id: props.id } })
  } catch (error) {
    if (form.value?.applyApiError(error) !== 'VALIDATION_FAILED') {
      showError(error)
    }
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div v-if="!draft" class="flex flex-col gap-4" aria-busy="true">
    <span class="sr-only" role="status">{{ t('common.loading') }}</span>
    <div class="skeleton size-18 rounded-md"></div>
    <div class="skeleton h-18 w-full"></div>
    <div class="skeleton h-11 w-full"></div>
  </div>
  <ItemForm
    v-else
    ref="form"
    v-model="draft"
    class="lg:max-w-160"
    id-prefix="edit"
    link-position="bottom"
    @submit="save"
  >
    <template #actions>
      <div class="action-bar">
        <button type="submit" class="btn btn-primary btn-lg btn-block lg:w-auto" :disabled="saving">
          {{ t('items.edit.save') }}
        </button>
      </div>
    </template>
  </ItemForm>
</template>
