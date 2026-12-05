<script setup lang="ts">
import { Gift, RotateCcw, ShoppingBag, Trash2 } from '@lucide/vue'
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'

import type { OwnerItem } from '@/types/api'
import ItemThumb from './ItemThumb.vue'

const props = defineProps<{ item: OwnerItem; busy?: boolean }>()
const emit = defineEmits<{ restore: [] }>()

const { t, d } = useI18n()
const statusIcon = computed(() =>
  props.item.status === 'BOUGHT_BY_OWNER'
    ? ShoppingBag
    : props.item.status === 'RECEIVED_AS_GIFT'
      ? Gift
      : Trash2,
)
</script>

<template>
  <article class="card owner-item relative" data-testid="archived-item">
    <ItemThumb :src="item.imageUrl" muted />
    <div class="flex min-w-0 flex-1 flex-col gap-1">
      <h3 class="t-h3 line-clamp-2 text-base">
        <RouterLink
          :to="{ name: 'item', params: { id: item.id } }"
          class="text-text no-underline after:absolute after:inset-0 after:content-['']"
        >
          {{ item.name }}
        </RouterLink>
      </h3>
      <span class="badge badge-neutral self-start">
        <component :is="statusIcon" class="icon icon-sm" aria-hidden="true" />
        {{ t(`items.status.${item.status}`) }}
      </span>
      <span class="t-caption">
        <time :datetime="item.statusChangedAt">{{
          d(new Date(item.statusChangedAt), 'short')
        }}</time>
      </span>
      <button
        type="button"
        class="btn btn-secondary btn-sm relative z-10 mt-1 min-h-11 self-start"
        :disabled="busy"
        @click="emit('restore')"
      >
        <RotateCcw class="icon" aria-hidden="true" />{{ t('items.actions.restore') }}
      </button>
    </div>
  </article>
</template>
