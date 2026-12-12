<script setup lang="ts">
import { List, Plus, RefreshCw, TriangleAlert } from '@lucide/vue'
import { onMounted, ref, useTemplateRef } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'

import { ApiError } from '@/api/problem'
import { wishlistsApi } from '@/api/wishlists'
import ListCard from '@/components/wishlists/ListCard.vue'
import ListFormDialog from '@/components/wishlists/ListFormDialog.vue'
import { emptyListDraft } from '@/components/wishlists/listDraft'
import { useApiErrorToast } from '@/composables/useApiErrorToast'
import { DESKTOP_QUERY, useMediaQuery } from '@/composables/useMediaQuery'
import { useListsStore } from '@/stores/lists'
import { useToastStore } from '@/stores/toast'
import type { WishlistRequest, WishlistSummary } from '@/types/api'

/** "My lists" overview (design P3 lists). Owner view: no reservation data anywhere (golden rule 1). */
const { t } = useI18n()
const router = useRouter()
const toast = useToastStore()
const listsStore = useListsStore()
const { showError } = useApiErrorToast()
const isDesktop = useMediaQuery(DESKTOP_QUERY)

const lists = ref<WishlistSummary[]>([])
const loading = ref(true)
const failed = ref(false)
const creating = ref(false)
const saving = ref(false)
const dialog = useTemplateRef<InstanceType<typeof ListFormDialog>>('dialog')

async function load(): Promise<void> {
  loading.value = true
  failed.value = false
  try {
    lists.value = (await wishlistsApi.list()).wishlists
    listsStore.setCount(lists.value.length)
  } catch {
    failed.value = true
  } finally {
    loading.value = false
  }
}
onMounted(load)

/** Desktop: a modal over the overview; mobile: the full-page form (design P3 listform). */
function newList(): void {
  if (isDesktop.value) {
    creating.value = true
  } else {
    void router.push({ name: 'list-new' })
  }
}

async function create(request: WishlistRequest): Promise<void> {
  saving.value = true
  try {
    const created = await wishlistsApi.create(request)
    toast.show('success', 'lists.toast.created', { name: created.name })
    creating.value = false
    await router.push({ name: 'list', params: { id: created.id } })
  } catch (error) {
    if (!(
      error instanceof ApiError && dialog.value?.applyApiError(error) === 'VALIDATION_FAILED'
    )) {
      showError(error)
    }
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <Teleport v-if="isDesktop" defer to="#page-actions">
    <button type="button" class="btn btn-primary" @click="newList">
      <Plus class="icon" aria-hidden="true" />{{ t('lists.overview.new') }}
    </button>
  </Teleport>

  <div v-if="loading" class="flex flex-col gap-3 lg:grid lg:grid-cols-4 lg:gap-5" aria-busy="true">
    <span class="sr-only" role="status">{{ t('lists.overview.loading') }}</span>
    <div v-for="n in 4" :key="n" class="card flex flex-col gap-3 p-5">
      <div class="skeleton h-5.5 w-[55%] rounded-full"></div>
      <div class="skeleton h-5.5 w-[70%]"></div>
      <div class="skeleton h-4 w-[90%]"></div>
    </div>
  </div>

  <div v-else-if="failed" class="banner banner-danger" role="alert">
    <TriangleAlert class="icon" aria-hidden="true" />
    <div class="flex-1">
      <strong>{{ t('lists.overview.errorTitle') }}</strong>
      <p>{{ t('lists.overview.errorText') }}</p>
      <div class="actions">
        <button type="button" class="btn btn-secondary" @click="load">
          <RefreshCw class="icon" aria-hidden="true" />{{ t('lists.overview.retry') }}
        </button>
      </div>
    </div>
  </div>

  <div v-else-if="lists.length === 0" class="empty my-auto" data-testid="lists-empty">
    <div class="empty-art bg-accent-100 text-accent-700" aria-hidden="true">
      <List class="icon icon-xl" />
    </div>
    <h2 class="t-h2">{{ t('lists.overview.emptyTitle') }}</h2>
    <p class="t-body text-text-muted max-w-80">{{ t('lists.overview.emptyText') }}</p>
    <div class="mt-2 flex w-full flex-col gap-2 lg:w-auto">
      <button type="button" class="btn btn-primary btn-lg btn-block" @click="newList">
        <Plus class="icon" aria-hidden="true" />{{ t('lists.overview.new') }}
      </button>
    </div>
  </div>

  <div
    v-else
    class="flex flex-col gap-3 lg:grid lg:grid-cols-[repeat(auto-fill,minmax(15rem,1fr))] lg:gap-5"
  >
    <ListCard v-for="list in lists" :key="list.id" :list="list" />
  </div>

  <div v-if="!loading && !failed && lists.length > 0" class="fab-zone lg:hidden">
    <button type="button" class="btn btn-primary fab" @click="newList">
      <Plus class="icon" aria-hidden="true" />{{ t('lists.overview.new') }}
    </button>
  </div>

  <ListFormDialog
    v-if="creating"
    ref="dialog"
    :title="t('lists.form.titleNew')"
    :submit-label="t('lists.form.create')"
    :initial="emptyListDraft()"
    :busy="saving"
    @close="creating = false"
    @submit="create"
  />
</template>
