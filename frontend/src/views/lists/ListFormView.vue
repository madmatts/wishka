<script setup lang="ts">
import { Trash2 } from '@lucide/vue'
import { onBeforeUnmount, ref, useTemplateRef, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'

import { ApiError } from '@/api/problem'
import { wishlistsApi } from '@/api/wishlists'
import ConfirmDialog from '@/components/profile/ConfirmDialog.vue'
import ListForm from '@/components/wishlists/ListForm.vue'
import { draftFromList, emptyListDraft, type ListDraft } from '@/components/wishlists/listDraft'
import { useApiErrorToast } from '@/composables/useApiErrorToast'
import { usePageStore } from '@/stores/page'
import { useToastStore } from '@/stores/toast'
import type { WishlistRequest } from '@/types/api'

/** Create (no id) or edit a list on a full page (design P3 listform mobile). */
const props = defineProps<{ id?: number }>()

const { t } = useI18n()
const router = useRouter()
const toast = useToastStore()
const page = usePageStore()
const { showError } = useApiErrorToast()

const draft = ref<ListDraft | null>(props.id === undefined ? emptyListDraft() : null)
const listName = ref('')
const saving = ref(false)
const confirmDelete = ref(false)
const form = useTemplateRef<InstanceType<typeof ListForm>>('form')

watch(
  () => props.id,
  async (id) => {
    page.setTitle(t(id === undefined ? 'lists.form.titleNew' : 'lists.form.titleEdit'))
    if (id === undefined) {
      return
    }
    try {
      const list = await wishlistsApi.get(id)
      listName.value = list.name
      draft.value = draftFromList(list)
    } catch (error) {
      showError(error)
      await router.replace({ name: 'lists' })
    }
  },
  { immediate: true },
)
onBeforeUnmount(() => page.setTitle(null))

async function save(request: WishlistRequest): Promise<void> {
  saving.value = true
  try {
    if (props.id === undefined) {
      const created = await wishlistsApi.create(request)
      toast.show('success', 'lists.toast.created', { name: created.name })
      await router.replace({ name: 'list', params: { id: created.id } })
    } else {
      await wishlistsApi.update(props.id, request)
      toast.show('success', 'lists.toast.saved')
      await router.push({ name: 'list', params: { id: props.id } })
    }
  } catch (error) {
    if (!(error instanceof ApiError && form.value?.applyApiError(error) === 'VALIDATION_FAILED')) {
      showError(error)
    }
  } finally {
    saving.value = false
  }
}

async function remove(): Promise<void> {
  if (props.id === undefined) {
    return
  }
  saving.value = true
  try {
    await wishlistsApi.remove(props.id)
    toast.show('success', 'lists.toast.deleted', { name: listName.value })
    await router.replace({ name: 'lists' })
  } catch (error) {
    showError(error)
  } finally {
    saving.value = false
    confirmDelete.value = false
  }
}
</script>

<template>
  <div v-if="!draft" class="flex flex-col gap-4" aria-busy="true">
    <span class="sr-only" role="status">{{ t('common.loading') }}</span>
    <div class="skeleton h-11 w-full"></div>
    <div class="skeleton h-36 w-full"></div>
  </div>
  <ListForm v-else ref="form" v-model="draft" class="lg:max-w-160" @submit="save">
    <template v-if="id !== undefined" #extra>
      <div class="flex flex-col items-start gap-1">
        <button type="button" class="btn btn-ghost text-danger-700" @click="confirmDelete = true">
          <Trash2 class="icon" aria-hidden="true" />{{ t('lists.form.delete') }}
        </button>
        <p class="t-caption">{{ t('lists.form.deleteHint') }}</p>
      </div>
    </template>
    <template #actions>
      <div class="action-bar">
        <button type="submit" class="btn btn-primary btn-lg btn-block lg:w-auto" :disabled="saving">
          {{ id === undefined ? t('lists.form.create') : t('lists.form.save') }}
        </button>
      </div>
    </template>
  </ListForm>
  <ConfirmDialog
    v-if="confirmDelete"
    :title="t('lists.delete.title')"
    :text="t('lists.delete.text', { name: listName })"
    :confirm-label="t('lists.delete.confirm')"
    :busy="saving"
    @close="confirmDelete = false"
    @confirm="remove"
  />
</template>
