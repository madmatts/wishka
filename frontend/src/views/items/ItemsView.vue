<script setup lang="ts">
import { Archive, ClipboardPaste, Gift, Link, Plus, RefreshCw, TriangleAlert } from '@lucide/vue'
import { storeToRefs } from 'pinia'
import { computed, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'

import { itemsApi } from '@/api/items'
import ArchivedItemCard from '@/components/items/ArchivedItemCard.vue'
import ItemCard from '@/components/items/ItemCard.vue'
import ItemLimitSheet from '@/components/items/ItemLimitSheet.vue'
import HomeHints from '@/components/pwa/HomeHints.vue'
import ConfirmDialog from '@/components/profile/ConfirmDialog.vue'
import { useItemActions } from '@/composables/useItemActions'
import { DESKTOP_QUERY, useMediaQuery } from '@/composables/useMediaQuery'
import { useAuthStore } from '@/stores/auth'
import { useItemsStore } from '@/stores/items'
import { useToastStore } from '@/stores/toast'
import type { ItemView, OwnerItem } from '@/types/api'
import { isHttpUrl } from '@/utils/shop'

/** Items an unverified account may keep (D-6); the backend enforces it, this only avoids a wasted form. */
const UNVERIFIED_LIMIT = 5

const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const toast = useToastStore()
const itemsStore = useItemsStore()
const { activeCount, archiveCount } = storeToRefs(itemsStore)
const { user, needsVerification } = storeToRefs(useAuthStore())
const isDesktop = useMediaQuery(DESKTOP_QUERY)

const view = computed<ItemView>(() => (route.query.view === 'archive' ? 'ARCHIVE' : 'ACTIVE'))
const items = ref<OwnerItem[]>([])
const loading = ref(true)
const failed = ref(false)
const pastedUrl = ref('')
const limitOpen = ref(false)

async function load(): Promise<void> {
  loading.value = true
  failed.value = false
  try {
    const list = await itemsApi.list(view.value)
    items.value = list.items
    itemsStore.setCounts(list)
  } catch {
    failed.value = true
  } finally {
    loading.value = false
  }
}
watch(view, load, { immediate: true })

const { busyId, pendingDelete, setStatus, askDelete, confirmDelete } = useItemActions(load)

function selectView(target: ItemView): void {
  void router.replace({ query: target === 'ARCHIVE' ? { view: 'archive' } : {} })
}

/** Unverified accounts at the limit see the explanation instead of an empty form (design P1 limit-items). */
function canAdd(): boolean {
  if (needsVerification.value && (activeCount.value ?? 0) >= UNVERIFIED_LIMIT) {
    limitOpen.value = true
    return false
  }
  return true
}

async function addFromLink(url?: string): Promise<void> {
  if (!canAdd()) {
    return
  }
  await router.push({ name: 'item-new', query: url ? { url } : {} })
}

function addManually(): void {
  if (canAdd()) {
    void router.push({ name: 'item-new', query: { manual: '1' } })
  }
}

/** Mobile: "Paste link from clipboard" (CLAUDE.md §8). Falls back to the empty add form. */
async function pasteFromClipboard(): Promise<void> {
  let text = ''
  try {
    text = (await navigator.clipboard.readText()).trim()
  } catch {
    // Permission denied or unsupported: the user pastes into the field instead.
  }
  if (isHttpUrl(text)) {
    await addFromLink(text)
    return
  }
  toast.show('info', 'items.add.clipboardEmpty')
  await addFromLink()
}

async function submitPasted(): Promise<void> {
  await addFromLink(pastedUrl.value.trim() || undefined)
}

function edit(item: OwnerItem): void {
  void router.push({ name: isDesktop.value ? 'item' : 'item-edit', params: { id: item.id } })
}
</script>

<template>
  <HomeHints />
  <!-- Desktop: paste a link right on the list (design P2 items-default-desktop). -->
  <form
    class="card hidden items-end gap-3 px-5 py-4 lg:flex"
    :aria-label="t('items.list.addAria')"
    @submit.prevent="submitPasted"
  >
    <div class="field flex-1">
      <label class="label" for="paste-url">{{ t('items.list.pasteLabel') }}</label>
      <div class="control">
        <Link class="icon" aria-hidden="true" />
        <input
          id="paste-url"
          v-model="pastedUrl"
          class="input has-icon"
          type="url"
          inputmode="url"
          placeholder="https://…"
          autocomplete="off"
        />
      </div>
    </div>
    <button class="btn btn-primary btn-lg" type="submit">
      <Plus class="icon" aria-hidden="true" />{{ t('items.list.add') }}
    </button>
    <button type="button" class="btn btn-ghost btn-lg" @click="addManually">
      {{ t('items.add.withoutLink') }}
    </button>
  </form>

  <button
    v-if="view === 'ACTIVE' && (loading || items.length > 0)"
    type="button"
    class="btn btn-secondary btn-lg btn-block lg:hidden"
    @click="pasteFromClipboard"
  >
    <ClipboardPaste class="icon" aria-hidden="true" />{{ t('items.add.paste') }}
  </button>

  <div class="tabs" role="tablist" :aria-label="t('items.list.tabs')">
    <button
      type="button"
      class="tab"
      role="tab"
      :aria-selected="view === 'ACTIVE'"
      @click="selectView('ACTIVE')"
    >
      {{
        activeCount === null
          ? t('items.list.activeNoCount')
          : t('items.list.active', { count: activeCount })
      }}
    </button>
    <button
      type="button"
      class="tab"
      role="tab"
      :aria-selected="view === 'ARCHIVE'"
      @click="selectView('ARCHIVE')"
    >
      {{
        archiveCount === null
          ? t('items.list.archiveNoCount')
          : t('items.list.archive', { count: archiveCount })
      }}
    </button>
  </div>

  <div v-if="loading" class="flex flex-col gap-3" aria-busy="true">
    <span class="sr-only" role="status">{{ t('common.loading') }}</span>
    <div v-for="n in 4" :key="n" class="card owner-item">
      <div class="skeleton size-18 rounded-md"></div>
      <div class="flex flex-1 flex-col gap-2">
        <div class="skeleton h-4 w-[85%]"></div>
        <div class="skeleton h-3.5 w-[40%]"></div>
        <div class="skeleton h-4.5 w-[30%]"></div>
      </div>
    </div>
  </div>

  <div v-else-if="failed" class="banner banner-danger" role="alert">
    <TriangleAlert class="icon" aria-hidden="true" />
    <div class="flex-1">
      <strong>{{ t('items.list.errorTitle') }}</strong>
      <p>{{ t('items.list.errorText') }}</p>
      <div class="actions">
        <button type="button" class="btn btn-secondary" @click="load">
          <RefreshCw class="icon" aria-hidden="true" />{{ t('items.list.retry') }}
        </button>
      </div>
    </div>
  </div>

  <template v-else-if="view === 'ACTIVE'">
    <div v-if="items.length === 0" class="empty my-auto" data-testid="items-empty">
      <div class="empty-art bg-accent-100 text-accent-700" aria-hidden="true">
        <Gift class="icon icon-xl" />
      </div>
      <h2 class="t-h2">{{ t('items.empty.title') }}</h2>
      <p class="t-body text-text-muted max-w-80">
        {{ isDesktop ? t('items.empty.textDesktop') : t('items.empty.textMobile') }}
      </p>
      <div class="mt-2 flex w-full flex-col gap-2">
        <button
          type="button"
          class="btn btn-primary btn-lg btn-block lg:hidden"
          @click="pasteFromClipboard"
        >
          <ClipboardPaste class="icon" aria-hidden="true" />{{ t('items.add.paste') }}
        </button>
        <button type="button" class="btn btn-ghost btn-block" @click="addManually">
          {{ t('items.add.withoutLink') }}
        </button>
      </div>
      <ol class="t-caption mx-auto flex max-w-75 flex-col gap-1 pl-5 text-left lg:hidden">
        <li>{{ t('items.empty.step1') }}</li>
        <li>{{ t('items.empty.step2') }}</li>
        <li>{{ t('items.empty.step3') }}</li>
      </ol>
    </div>
    <div
      v-else
      class="flex flex-col gap-3 lg:grid lg:grid-cols-[repeat(auto-fill,minmax(15rem,1fr))] lg:gap-5"
    >
      <ItemCard
        v-for="item in items"
        :key="item.id"
        :item="item"
        :layout="isDesktop ? 'grid' : 'row'"
        @edit="edit(item)"
        @status="(status) => setStatus(item, status)"
        @delete="askDelete(item)"
      />
    </div>
  </template>

  <template v-else>
    <div v-if="items.length === 0" class="empty my-auto" data-testid="archive-empty">
      <div class="empty-art bg-neutral-100 text-neutral-600" aria-hidden="true">
        <Archive class="icon icon-xl" />
      </div>
      <h2 class="t-h2">{{ t('items.archive.emptyTitle') }}</h2>
      <p class="t-body text-text-muted max-w-80">{{ t('items.archive.emptyText') }}</p>
    </div>
    <template v-else>
      <p class="t-caption">{{ t('items.archive.caption') }}</p>
      <div
        class="flex flex-col gap-3 lg:grid lg:grid-cols-[repeat(auto-fill,minmax(20rem,1fr))] lg:gap-5"
      >
        <ArchivedItemCard
          v-for="item in items"
          :key="item.id"
          :item="item"
          :busy="busyId === item.id"
          @restore="setStatus(item, 'ACTIVE')"
        />
      </div>
    </template>
  </template>

  <div v-if="view === 'ACTIVE' && !loading && items.length > 0" class="fab-zone lg:hidden">
    <button type="button" class="btn btn-primary fab" @click="addFromLink()">
      <Plus class="icon" aria-hidden="true" />{{ t('items.list.add') }}
    </button>
  </div>

  <ConfirmDialog
    v-if="pendingDelete"
    :title="t('items.delete.title')"
    :text="t('items.delete.text', { name: pendingDelete.name })"
    :confirm-label="t('items.delete.confirm')"
    @close="pendingDelete = null"
    @confirm="confirmDelete"
  />
  <ItemLimitSheet
    v-if="limitOpen && user"
    :max="UNVERIFIED_LIMIT"
    :email="user.email"
    @close="limitOpen = false"
  />
</template>
