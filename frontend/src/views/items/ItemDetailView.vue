<script setup lang="ts">
import { Archive, ExternalLink, Lock, Pencil, RotateCcw } from '@lucide/vue'
import { computed, onBeforeUnmount, ref, useTemplateRef, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'

import { itemsApi } from '@/api/items'
import { ApiError } from '@/api/problem'
import ItemForm from '@/components/items/ItemForm.vue'
import ItemMenu from '@/components/items/ItemMenu.vue'
import ItemThumb from '@/components/items/ItemThumb.vue'
import PriorityBadge from '@/components/items/PriorityBadge.vue'
import { draftFromItem, type ItemDraft } from '@/components/items/itemDraft'
import ConfirmDialog from '@/components/profile/ConfirmDialog.vue'
import { useApiErrorToast } from '@/composables/useApiErrorToast'
import { useItemActions } from '@/composables/useItemActions'
import { DESKTOP_QUERY, useMediaQuery } from '@/composables/useMediaQuery'
import { usePageStore } from '@/stores/page'
import { useToastStore } from '@/stores/toast'
import type { ItemRequest, OwnerItem } from '@/types/api'
import { formatPrice } from '@/utils/money'
import { shopHost } from '@/utils/shop'

/**
 * One item (design P2 item-detail). Mobile: a read view with "Edit" below; desktop: photo on the left, the edit form
 * on the right. Owner view only: there is nothing about reservations here (golden rule 1).
 */
const props = defineProps<{ id: number }>()

const { t, locale } = useI18n()
const router = useRouter()
const page = usePageStore()
const toast = useToastStore()
const { showError } = useApiErrorToast()
const isDesktop = useMediaQuery(DESKTOP_QUERY)

const item = ref<OwnerItem | null>(null)
const notFound = ref(false)
const draft = ref<ItemDraft | null>(null)
const saving = ref(false)
const form = useTemplateRef<InstanceType<typeof ItemForm>>('form')

const shop = computed(() => shopHost(item.value?.url ?? null))
const price = computed(() =>
  item.value?.price == null
    ? null
    : formatPrice(item.value.price, item.value.currency, locale.value),
)

async function load(): Promise<void> {
  try {
    show(await itemsApi.get(props.id))
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) {
      notFound.value = true
    } else {
      showError(error)
    }
  }
}

function show(loaded: OwnerItem): void {
  item.value = loaded
  draft.value = draftFromItem(loaded, locale.value)
}

watch(() => props.id, load, { immediate: true })
// Desktop shows the item's name as the page heading; mobile keeps the short "Item" in its top bar.
watch(
  [item, isDesktop],
  ([current, desktop]) => page.setTitle(desktop && current ? current.name : null),
  {
    immediate: true,
  },
)
onBeforeUnmount(() => page.setTitle(null))

const { pendingDelete, setStatus, askDelete, confirmDelete } = useItemActions(async (updated) => {
  if (updated.status === 'DELETED') {
    await router.push({ name: 'items' })
  } else {
    show(updated)
  }
})

async function save(request: ItemRequest): Promise<void> {
  saving.value = true
  try {
    show(await itemsApi.update(props.id, request))
    toast.show('success', 'items.toast.saved')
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
  <div v-if="notFound" class="empty card my-auto">
    <span class="empty-art"><Archive class="icon icon-xl" aria-hidden="true" /></span>
    <h2 class="t-h2">{{ t('errors.ITEM_NOT_FOUND') }}</h2>
    <RouterLink :to="{ name: 'items' }" class="btn btn-secondary">{{ t('nav.items') }}</RouterLink>
  </div>

  <div v-else-if="!item" class="flex flex-col gap-4" aria-busy="true">
    <span class="sr-only" role="status">{{ t('common.loading') }}</span>
    <div class="skeleton aspect-4/3 w-full rounded-md lg:max-w-105"></div>
    <div class="skeleton h-6 w-[70%]"></div>
    <div class="skeleton h-5 w-[30%]"></div>
  </div>

  <template v-else>
    <Teleport defer to="#page-actions">
      <ItemMenu
        :item="item"
        :variant="isDesktop ? 'button' : 'icon'"
        @status="(status) => setStatus(item!, status)"
        @delete="askDelete(item!)"
      />
    </Teleport>

    <div v-if="item.status !== 'ACTIVE'" class="banner banner-info" role="status">
      <Archive class="icon" aria-hidden="true" />
      <div class="flex-1">
        <strong>{{
          t('items.detail.archived', { status: t(`items.status.${item.status}`) })
        }}</strong>
        <div class="actions">
          <button type="button" class="btn btn-secondary" @click="setStatus(item, 'ACTIVE')">
            <RotateCcw class="icon" aria-hidden="true" />{{ t('items.actions.restore') }}
          </button>
        </div>
      </div>
    </div>

    <!-- Desktop: photo + edit form side by side -->
    <div
      v-if="isDesktop && draft"
      class="grid grid-cols-[26rem_minmax(0,40rem)] items-start gap-10"
    >
      <div class="flex flex-col gap-4">
        <ItemThumb :src="item.imageUrl" large />
        <a
          v-if="item.url"
          :href="item.url"
          target="_blank"
          rel="noopener noreferrer nofollow"
          class="btn btn-secondary"
        >
          <ExternalLink class="icon" aria-hidden="true" />{{ t('items.detail.openIn', { shop }) }}
        </a>
      </div>
      <ItemForm
        ref="form"
        v-model="draft"
        class="section-card"
        id-prefix="detail"
        link-position="bottom"
        @submit="save"
      >
        <template #actions>
          <div class="action-bar">
            <button type="submit" class="btn btn-primary btn-lg" :disabled="saving">
              {{ t('items.edit.save') }}
            </button>
          </div>
        </template>
      </ItemForm>
    </div>

    <!-- Mobile: read view -->
    <template v-else>
      <ItemThumb :src="item.imageUrl" large />
      <div class="flex flex-col gap-2">
        <h2 class="t-h2 break-words">{{ item.name }}</h2>
        <div class="flex flex-wrap items-center gap-2">
          <span v-if="price" class="t-price text-xl">{{ price }}</span>
          <PriorityBadge :priority="item.priority" />
        </div>
        <a
          v-if="item.url"
          :href="item.url"
          target="_blank"
          rel="noopener noreferrer nofollow"
          class="t-label flex min-h-11 items-center gap-1"
        >
          <ExternalLink class="icon icon-sm" aria-hidden="true" />{{
            t('items.detail.openIn', { shop })
          }}
        </a>
      </div>
      <section v-if="item.description" class="flex flex-col gap-1">
        <h3 class="t-label">{{ t('items.detail.description') }}</h3>
        <p class="t-body break-words whitespace-pre-line">{{ item.description }}</p>
      </section>
      <section
        v-if="item.note"
        class="bg-surface-sunken flex flex-col gap-1 rounded-md px-3.5 py-3"
      >
        <h3 class="t-label flex items-center gap-1">
          <Lock class="icon icon-sm" aria-hidden="true" />{{ t('items.detail.note') }}
        </h3>
        <p class="t-body break-words whitespace-pre-line">{{ item.note }}</p>
      </section>
      <div class="flex-1"></div>
      <div class="action-bar">
        <RouterLink
          :to="{ name: 'item-edit', params: { id: item.id } }"
          class="btn btn-secondary btn-lg btn-block"
        >
          <Pencil class="icon" aria-hidden="true" />{{ t('items.detail.edit') }}
        </RouterLink>
      </div>
    </template>
  </template>

  <ConfirmDialog
    v-if="pendingDelete"
    :title="t('items.delete.title')"
    :text="t('items.delete.text', { name: pendingDelete.name })"
    :confirm-label="t('items.delete.confirm')"
    @close="pendingDelete = null"
    @confirm="confirmDelete"
  />
</template>
