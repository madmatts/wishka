<script setup lang="ts">
import { Search } from '@lucide/vue'
import { computed, onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'

import { itemsApi } from '@/api/items'
import ItemThumb from '@/components/items/ItemThumb.vue'
import BaseDialog from '@/components/ui/BaseDialog.vue'
import { useApiErrorToast } from '@/composables/useApiErrorToast'
import type { OwnerItem } from '@/types/api'
import { formatPrice } from '@/utils/money'

/**
 * "Add from my items" (design P3 list-picker): searchable multi-select of the active pool. Items already on the list
 * are shown ticked and locked.
 */
const props = defineProps<{ onListIds: number[]; busy?: boolean }>()
const emit = defineEmits<{ close: []; add: [itemIds: number[]] }>()

const { t, locale } = useI18n()
const { showError } = useApiErrorToast()
const items = ref<OwnerItem[] | null>(null)
const query = ref('')
const selected = ref<number[]>([])

onMounted(async () => {
  try {
    items.value = (await itemsApi.list('ACTIVE')).items
  } catch (error) {
    showError(error)
    emit('close')
  }
})

const visible = computed(() => {
  const needle = query.value.trim().toLocaleLowerCase(locale.value)
  return (items.value ?? []).filter(
    (item) => !needle || item.name.toLocaleLowerCase(locale.value).includes(needle),
  )
})

function isOnList(item: OwnerItem): boolean {
  return props.onListIds.includes(item.id)
}

function caption(item: OwnerItem): string {
  if (isOnList(item)) {
    return t('lists.picker.alreadyOn')
  }
  return item.price === null
    ? t('lists.picker.noPrice')
    : formatPrice(item.price, item.currency, locale.value)
}
</script>

<template>
  <BaseDialog :title="t('lists.picker.title')" @close="emit('close')">
    <div class="control">
      <Search class="icon" aria-hidden="true" />
      <label class="sr-only" for="picker-search">{{ t('lists.picker.search') }}</label>
      <input
        id="picker-search"
        v-model="query"
        class="input has-icon"
        type="search"
        :placeholder="t('lists.picker.searchPlaceholder')"
        autocomplete="off"
      />
    </div>
    <div v-if="items === null" class="flex flex-col gap-2" aria-busy="true">
      <span class="sr-only" role="status">{{ t('common.loading') }}</span>
      <div v-for="n in 3" :key="n" class="skeleton h-12 w-full"></div>
    </div>
    <p v-else-if="items.length === 0" class="t-body text-text-muted">
      {{ t('lists.picker.empty') }}
    </p>
    <p v-else-if="visible.length === 0" class="t-body text-text-muted">
      {{ t('lists.picker.noResults') }}
    </p>
    <div v-else class="flex max-h-[26rem] flex-col overflow-y-auto">
      <label
        v-for="item in visible"
        :key="item.id"
        class="check border-border items-center border-b py-2.5"
        data-testid="picker-item"
      >
        <input
          v-if="isOnList(item)"
          type="checkbox"
          checked
          disabled
          :aria-describedby="`picker-caption-${item.id}`"
        />
        <input
          v-else
          v-model="selected"
          type="checkbox"
          :value="item.id"
          :aria-describedby="`picker-caption-${item.id}`"
        />
        <ItemThumb :src="item.imageUrl" class="size-12" />
        <span class="flex flex-1 flex-col">
          <span class="t-label line-clamp-2 text-base">{{ item.name }}</span>
          <span :id="`picker-caption-${item.id}`" class="t-caption">{{ caption(item) }}</span>
        </span>
      </label>
    </div>
    <button
      type="button"
      class="btn btn-primary btn-lg btn-block"
      :disabled="selected.length === 0 || busy"
      data-testid="picker-add"
      @click="emit('add', selected)"
    >
      {{
        selected.length === 0
          ? t('lists.picker.addNone')
          : t('lists.picker.add', { count: selected.length }, selected.length)
      }}
    </button>
  </BaseDialog>
</template>
