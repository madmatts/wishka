<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'

import type { ItemStatus, OwnerItem } from '@/types/api'
import { formatPrice } from '@/utils/money'
import { shopHost } from '@/utils/shop'
import ItemMenu from './ItemMenu.vue'
import ItemThumb from './ItemThumb.vue'
import PriorityBadge from './PriorityBadge.vue'

/**
 * The owner's item card (design P2 items). Deliberately has no place for reservation data (golden rule 1).
 * `row` = mobile list row, `grid` = desktop card.
 */
const props = withDefaults(
  defineProps<{ item: OwnerItem; layout: 'row' | 'grid'; removableFromList?: boolean }>(),
  { removableFromList: false },
)
const emit = defineEmits<{
  edit: []
  status: [status: ItemStatus]
  delete: []
  removeFromList: []
}>()

const { t, locale } = useI18n()
const shop = computed(() => shopHost(props.item.url))
const price = computed(() =>
  props.item.price === null
    ? null
    : formatPrice(props.item.price, props.item.currency, locale.value),
)
</script>

<template>
  <article
    class="card relative"
    :class="layout === 'row' ? 'owner-item' : 'flex flex-col gap-3 p-4'"
    data-testid="item-card"
  >
    <ItemThumb :src="item.imageUrl" :large="layout === 'grid'" />
    <div :class="layout === 'grid' ? 'contents' : 'flex min-w-0 flex-1 flex-col gap-1'">
      <div class="flex items-start gap-2">
        <h3 class="t-h3 line-clamp-2 flex-1 text-base">
          <RouterLink
            :to="{ name: 'item', params: { id: item.id } }"
            class="text-text no-underline after:absolute after:inset-0 after:content-['']"
          >
            {{ item.name }}
          </RouterLink>
        </h3>
        <ItemMenu
          v-if="layout === 'grid'"
          class="relative z-10 -mt-2.5 -mr-2.5"
          :item="item"
          with-edit
          :with-remove-from-list="removableFromList"
          @edit="emit('edit')"
          @remove-from-list="emit('removeFromList')"
          @status="(s) => emit('status', s)"
          @delete="emit('delete')"
        />
      </div>
      <span class="t-caption truncate">{{ shop ?? t('items.card.manual') }}</span>
      <div
        class="mt-0.5 flex flex-wrap items-center gap-2"
        :class="{ 'justify-between': layout === 'grid' }"
      >
        <span v-if="price" class="t-price">{{ price }}</span>
        <span v-else-if="layout === 'grid'" class="t-caption">{{ t('items.card.noPrice') }}</span>
        <PriorityBadge :priority="item.priority" />
      </div>
    </div>
    <ItemMenu
      v-if="layout === 'row'"
      class="relative z-10 -mt-2 -mr-2"
      :item="item"
      with-edit
      :with-remove-from-list="removableFromList"
      @edit="emit('edit')"
      @remove-from-list="emit('removeFromList')"
      @status="(s) => emit('status', s)"
      @delete="emit('delete')"
    />
  </article>
</template>
