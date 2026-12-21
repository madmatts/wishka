<script setup lang="ts">
import {
  ChevronDown,
  ChevronRight,
  ChevronUp,
  EyeOff,
  GripVertical,
  Link,
  ListPlus,
  Lock,
  Pencil,
  Plus,
  RefreshCw,
  Share2,
  TriangleAlert,
  Users,
} from '@lucide/vue'
import { computed, onBeforeUnmount, ref, useTemplateRef, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'

import { ApiError } from '@/api/problem'
import { wishlistsApi } from '@/api/wishlists'
import ItemCard from '@/components/items/ItemCard.vue'
import ConfirmDialog from '@/components/profile/ConfirmDialog.vue'
import ItemPickerDialog from '@/components/wishlists/ItemPickerDialog.vue'
import ListFormDialog from '@/components/wishlists/ListFormDialog.vue'
import { draftFromList } from '@/components/wishlists/listDraft'
import OccasionBadge from '@/components/wishlists/OccasionBadge.vue'
import ShareListDialog from '@/components/wishlists/ShareListDialog.vue'
import { useApiErrorToast } from '@/composables/useApiErrorToast'
import { useItemActions } from '@/composables/useItemActions'
import { DESKTOP_QUERY, useMediaQuery } from '@/composables/useMediaQuery'
import { usePageStore } from '@/stores/page'
import { useToastStore } from '@/stores/toast'
import type { OwnerItem, WishlistDetail, WishlistRequest } from '@/types/api'

/**
 * One list, owner view (design P3 list): its items in order, add from the pool, new item, remove, reorder, edit and
 * share. Owner view: no reservation data anywhere (golden rule 1).
 */
const props = defineProps<{
  id: number
  /** The owner opened their own public link (D-31, golden rule 1): say that others see it differently. */
  fromPublicLink?: boolean
}>()

const { t } = useI18n()
const router = useRouter()
const toast = useToastStore()
const page = usePageStore()
const { showError } = useApiErrorToast()
const isDesktop = useMediaQuery(DESKTOP_QUERY)

const list = ref<WishlistDetail | null>(null)
const failed = ref(false)
const busy = ref(false)
const pickerOpen = ref(false)
const shareOpen = ref(false)
const editing = ref(false)
const pendingRemove = ref<OwnerItem | null>(null)
const reordering = ref<OwnerItem[] | null>(null)
const reorderStatus = ref('')
const dragIndex = ref<number | null>(null)
const editDialog = useTemplateRef<InstanceType<typeof ListFormDialog>>('editDialog')

async function load(): Promise<void> {
  failed.value = false
  try {
    list.value = await wishlistsApi.get(props.id)
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) {
      showError(error)
      await router.replace({ name: 'lists' })
      return
    }
    failed.value = true
  }
}
watch(() => props.id, load, { immediate: true })

watch(
  [list, reordering],
  ([current, order]) => page.setTitle(order ? t('lists.reorder.title') : (current?.name ?? null)),
  { immediate: true },
)
onBeforeUnmount(() => page.setTitle(null))

// Item menu actions (edit, bought, received, delete) work as in "My items"; archived items drop off the list.
const { pendingDelete, setStatus, askDelete, confirmDelete } = useItemActions(load)

const sharedNames = computed(() =>
  (list.value?.sharedWith ?? []).map((circle) => circle.name).join(', '),
)
const itemsCaption = computed(() =>
  list.value
    ? t('lists.overview.itemCount', { count: list.value.items.length }, list.value.items.length)
    : '',
)

async function run(action: () => Promise<WishlistDetail>): Promise<boolean> {
  busy.value = true
  try {
    list.value = await action()
    return true
  } catch (error) {
    showError(error)
    return false
  } finally {
    busy.value = false
  }
}

async function addFromPool(itemIds: number[]): Promise<void> {
  if (!list.value) {
    return
  }
  const current = list.value.items.map((item) => item.id)
  if (await run(() => wishlistsApi.setItems(props.id, [...current, ...itemIds]))) {
    pickerOpen.value = false
    toast.show('success', 'lists.toast.added', { count: itemIds.length })
  }
}

function newItem(): void {
  void router.push({ name: 'item-new', query: { list: String(props.id) } })
}

async function confirmRemove(): Promise<void> {
  const item = pendingRemove.value
  pendingRemove.value = null
  if (item && (await run(() => wishlistsApi.removeItem(props.id, item.id)))) {
    toast.show(
      'success',
      'lists.remove.done',
      {},
      {
        labelKey: 'common.undo',
        run: () => void run(() => wishlistsApi.addItem(props.id, item.id)),
      },
    )
  }
}

function edit(item: OwnerItem): void {
  void router.push({ name: isDesktop.value ? 'item' : 'item-edit', params: { id: item.id } })
}

function editList(): void {
  if (isDesktop.value) {
    editing.value = true
  } else {
    void router.push({ name: 'list-edit', params: { id: props.id } })
  }
}

async function saveList(request: WishlistRequest): Promise<void> {
  busy.value = true
  try {
    list.value = await wishlistsApi.update(props.id, request)
    editing.value = false
    toast.show('success', 'lists.toast.saved')
  } catch (error) {
    if (!(
      error instanceof ApiError && editDialog.value?.applyApiError(error) === 'VALIDATION_FAILED'
    )) {
      showError(error)
    }
  } finally {
    busy.value = false
  }
}

async function share(action: 'create' | 'regenerate' | 'revoke'): Promise<void> {
  const ok = await run(() =>
    action === 'revoke'
      ? wishlistsApi.revokeShareLink(props.id)
      : wishlistsApi.createShareLink(props.id),
  )
  if (ok) {
    toast.show(
      'success',
      `lists.share.${action === 'create' ? 'created' : action === 'regenerate' ? 'regenerated' : 'revoked'}`,
    )
  }
}

// --- reorder (drag by the handle, or the accessible up/down buttons) ---------------------------------------------

function startReorder(): void {
  reordering.value = list.value ? [...list.value.items] : null
}

function move(from: number, to: number): void {
  const order = reordering.value
  if (!order || to < 0 || to >= order.length || from === to) {
    return
  }
  const [item] = order.splice(from, 1)
  order.splice(to, 0, item!)
  reorderStatus.value = t('lists.reorder.moved', {
    name: item!.name,
    position: to + 1,
    total: order.length,
  })
}

function onDrop(index: number): void {
  if (dragIndex.value !== null) {
    move(dragIndex.value, index)
  }
  dragIndex.value = null
}

async function finishReorder(): Promise<void> {
  const order = reordering.value
  if (!order) {
    return
  }
  const unchanged = order.every((item, index) => item.id === list.value?.items[index]?.id)
  if (
    unchanged ||
    (await run(() =>
      wishlistsApi.setItems(
        props.id,
        order.map((item) => item.id),
      ),
    ))
  ) {
    if (!unchanged) {
      toast.show('success', 'lists.toast.orderSaved')
    }
    reordering.value = null
  }
}
</script>

<template>
  <div v-if="failed" class="banner banner-danger" role="alert">
    <TriangleAlert class="icon" aria-hidden="true" />
    <div class="flex-1">
      <strong>{{ t('lists.detail.errorTitle') }}</strong>
      <p>{{ t('lists.overview.errorText') }}</p>
      <div class="actions">
        <button type="button" class="btn btn-secondary" @click="load">
          <RefreshCw class="icon" aria-hidden="true" />{{ t('lists.overview.retry') }}
        </button>
      </div>
    </div>
  </div>

  <div v-else-if="!list" class="flex flex-col gap-3" aria-busy="true">
    <span class="sr-only" role="status">{{ t('common.loading') }}</span>
    <div class="skeleton h-5.5 w-[55%] rounded-full"></div>
    <div v-for="n in 3" :key="n" class="skeleton h-24 w-full"></div>
  </div>

  <!-- Reorder mode (design P3 list-reorder) -->
  <template v-else-if="reordering">
    <Teleport defer to="#page-actions">
      <button
        type="button"
        class="btn btn-primary mr-2 lg:mr-0"
        :disabled="busy"
        @click="finishReorder"
      >
        {{ t('lists.reorder.done') }}
      </button>
    </Teleport>
    <p class="t-caption">{{ t('lists.reorder.hint') }}</p>
    <ol class="m-0 flex list-none flex-col gap-3 p-0 lg:max-w-160">
      <li
        v-for="(item, index) in reordering"
        :key="item.id"
        class="card flex items-center gap-2 py-2 pr-2 pl-1"
        :class="{ 'border-primary-400 shadow-lg': dragIndex === index }"
        draggable="true"
        data-testid="reorder-item"
        @dragstart="dragIndex = index"
        @dragover.prevent
        @drop.prevent="onDrop(index)"
        @dragend="dragIndex = null"
      >
        <span class="btn btn-ghost btn-icon cursor-grab" aria-hidden="true">
          <GripVertical class="icon" />
        </span>
        <span class="t-label line-clamp-2 flex-1 text-base">{{ item.name }}</span>
        <button
          type="button"
          class="btn btn-ghost btn-icon"
          :aria-label="t('lists.reorder.up', { name: item.name })"
          :disabled="index === 0"
          @click="move(index, index - 1)"
        >
          <ChevronUp class="icon" aria-hidden="true" />
        </button>
        <button
          type="button"
          class="btn btn-ghost btn-icon"
          :aria-label="t('lists.reorder.down', { name: item.name })"
          :disabled="index === reordering.length - 1"
          @click="move(index, index + 1)"
        >
          <ChevronDown class="icon" aria-hidden="true" />
        </button>
      </li>
    </ol>
    <p class="sr-only" role="status" aria-live="assertive">{{ reorderStatus }}</p>
  </template>

  <template v-else>
    <Teleport defer to="#page-actions">
      <template v-if="isDesktop">
        <button type="button" class="btn btn-secondary" @click="pickerOpen = true">
          <ListPlus class="icon" aria-hidden="true" />{{ t('lists.detail.fromItems') }}
        </button>
        <button
          v-if="list.items.length > 1"
          type="button"
          class="btn btn-ghost"
          @click="startReorder"
        >
          {{ t('lists.detail.reorder') }}
        </button>
      </template>
      <button
        type="button"
        class="btn btn-ghost btn-icon"
        :aria-label="t('lists.detail.edit')"
        data-testid="list-edit"
        @click="editList"
      >
        <Pencil class="icon" aria-hidden="true" />
      </button>
    </Teleport>

    <div v-if="fromPublicLink" class="banner banner-info" role="note" data-testid="own-link-hint">
      <EyeOff class="icon" aria-hidden="true" />
      <div>
        <strong>{{ t('lists.ownLink.title') }}</strong>
        <p>{{ t('lists.ownLink.text') }}</p>
      </div>
    </div>

    <OccasionBadge
      :occasion="list.occasion"
      :label="list.occasionLabel"
      :date="list.occasionDate"
      :extra="itemsCaption"
    />

    <div
      class="flex flex-col gap-4 lg:grid lg:grid-cols-[minmax(0,1fr)_20rem] lg:items-start lg:gap-8"
    >
      <div class="flex flex-col gap-4">
        <!-- Mobile: sharing status card opens the share sheet -->
        <button
          type="button"
          class="card flex items-center gap-3 px-3.5 py-3 text-left lg:hidden"
          @click="shareOpen = true"
        >
          <span class="thumb bg-primary-50 text-primary-700 size-10">
            <Users v-if="sharedNames" class="icon" aria-hidden="true" />
            <Link v-else-if="list.shareLink" class="icon" aria-hidden="true" />
            <Lock v-else class="icon" aria-hidden="true" />
          </span>
          <span class="flex min-w-0 flex-1 flex-col">
            <span class="t-label" data-testid="share-status">
              {{
                sharedNames
                  ? t('lists.detail.sharedWith', { names: sharedNames })
                  : list.shareLink
                    ? t('lists.detail.publicShared')
                    : t('lists.detail.private')
              }}
            </span>
            <span class="t-caption">
              {{
                list.shareLink ? t('lists.detail.sharedLinkOn') : t('lists.detail.sharedLinkOff')
              }}
            </span>
          </span>
          <ChevronRight class="icon" aria-hidden="true" />
        </button>

        <div v-if="list.items.length === 0" class="empty my-auto" data-testid="list-empty">
          <div class="empty-art bg-accent-100 text-accent-700" aria-hidden="true">
            <ListPlus class="icon icon-xl" />
          </div>
          <h2 class="t-h2">{{ t('lists.detail.emptyTitle') }}</h2>
          <p class="t-body text-text-muted max-w-80">{{ t('lists.detail.emptyText') }}</p>
          <div class="mt-2 flex w-full flex-col gap-2 lg:w-auto">
            <button
              type="button"
              class="btn btn-primary btn-lg btn-block"
              @click="pickerOpen = true"
            >
              <ListPlus class="icon" aria-hidden="true" />{{ t('lists.detail.addFromItems') }}
            </button>
            <button type="button" class="btn btn-ghost btn-block" @click="newItem">
              <Plus class="icon" aria-hidden="true" />{{ t('lists.detail.newItem') }}
            </button>
          </div>
        </div>

        <template v-else>
          <div class="flex gap-2 lg:hidden">
            <button type="button" class="btn btn-secondary flex-1" @click="pickerOpen = true">
              <ListPlus class="icon" aria-hidden="true" />{{ t('lists.detail.fromItems') }}
            </button>
            <button type="button" class="btn btn-ghost flex-1" @click="newItem">
              <Plus class="icon" aria-hidden="true" />{{ t('lists.detail.newItem') }}
            </button>
          </div>
          <div class="flex items-center justify-between lg:hidden">
            <h2 class="t-h3">{{ t('lists.detail.items') }}</h2>
            <button
              v-if="list.items.length > 1"
              type="button"
              class="btn btn-ghost btn-sm min-h-11"
              @click="startReorder"
            >
              {{ t('lists.detail.reorder') }}
            </button>
          </div>
          <ol
            class="m-0 flex list-none flex-col gap-3 p-0 lg:grid lg:grid-cols-[repeat(auto-fill,minmax(15rem,1fr))] lg:gap-5"
          >
            <li v-for="item in list.items" :key="item.id">
              <ItemCard
                :item="item"
                :layout="isDesktop ? 'grid' : 'row'"
                removable-from-list
                @edit="edit(item)"
                @status="(status) => setStatus(item, status)"
                @delete="askDelete(item)"
                @remove-from-list="pendingRemove = item"
              />
            </li>
          </ol>
        </template>
      </div>

      <!-- Desktop: who can see the list -->
      <aside class="section-card hidden lg:flex">
        <h2 class="t-h3">{{ t('lists.detail.whoSees') }}</h2>
        <div class="rows">
          <div v-for="circle in list.sharedWith" :key="circle.id" class="row-item">
            <span class="lead"><Users class="icon" aria-hidden="true" /></span>
            <span class="t-label min-w-0 flex-1 truncate">{{ circle.name }}</span>
          </div>
          <div class="row-item">
            <span class="lead"><Link class="icon" aria-hidden="true" /></span>
            <span class="flex flex-1 flex-col">
              <span class="t-label">{{ t('lists.detail.publicLink') }}</span>
              <span class="t-caption">
                {{ list.shareLink ? t('lists.detail.linkOn') : t('lists.detail.linkOff') }}
              </span>
            </span>
          </div>
        </div>
        <button type="button" class="btn btn-primary btn-block" @click="shareOpen = true">
          <Share2 class="icon" aria-hidden="true" />{{ t('lists.detail.share') }}
        </button>
      </aside>
    </div>

    <div class="action-bar lg:hidden">
      <button type="button" class="btn btn-primary btn-lg btn-block" @click="shareOpen = true">
        <Share2 class="icon" aria-hidden="true" />{{ t('lists.detail.share') }}
      </button>
    </div>
  </template>

  <ItemPickerDialog
    v-if="pickerOpen && list"
    :on-list-ids="list.items.map((item) => item.id)"
    :busy="busy"
    @close="pickerOpen = false"
    @add="addFromPool"
  />
  <ShareListDialog
    v-if="shareOpen && list"
    :wishlist-id="list.id"
    :share-link="list.shareLink"
    :busy="busy"
    @close="shareOpen = false"
    @create="share('create')"
    @regenerate="share('regenerate')"
    @revoke="share('revoke')"
    @circles="list.sharedWith = $event"
  />
  <ListFormDialog
    v-if="editing && list"
    ref="editDialog"
    :title="t('lists.form.titleEdit')"
    :submit-label="t('lists.form.save')"
    :initial="draftFromList(list)"
    :busy="busy"
    @close="editing = false"
    @submit="saveList"
  />
  <ConfirmDialog
    v-if="pendingRemove && list"
    :title="t('lists.remove.title')"
    :text="t('lists.remove.text', { item: pendingRemove.name, list: list.name })"
    :confirm-label="t('lists.remove.confirm')"
    @close="pendingRemove = null"
    @confirm="confirmRemove"
  />
  <ConfirmDialog
    v-if="pendingDelete"
    :title="t('items.delete.title')"
    :text="t('items.delete.text', { name: pendingDelete.name })"
    :confirm-label="t('items.delete.confirm')"
    @close="pendingDelete = null"
    @confirm="confirmDelete"
  />
</template>
