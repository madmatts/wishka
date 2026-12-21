<script setup lang="ts">
import { ExternalLink } from '@lucide/vue'
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import type { RouteLocationRaw } from 'vue-router'

import ItemThumb from '@/components/items/ItemThumb.vue'
import PriorityBadge from '@/components/items/PriorityBadge.vue'
import type { GiftDetails, ReservationStatus } from '@/types/giver'
import { formatPrice } from '@/utils/money'
import { isHttpUrl, shopHost } from '@/utils/shop'
import GiftActions from '@/components/reservations/GiftActions.vue'
import ReservationBadge from './ReservationBadge.vue'

/**
 * An item on someone else's list (design P5 giver-list, public-list). Separate from the owner's `ItemCard` on purpose
 * (golden rule 1).
 */
const props = withDefaults(
  defineProps<{
    item: GiftDetails
    status: ReservationStatus
    dueAt?: string | null
    /** The item's own page; without one the card shows the whole description. */
    to?: RouteLocationRaw
    /** The viewer may reserve: an account with a confirmed email (D-45). */
    canReserve?: boolean
  }>(),
  { dueAt: null, to: undefined, canReserve: false },
)
const emit = defineEmits<{ reserve: []; ask: [] }>()

const { t, locale } = useI18n()
const price = computed(() =>
  props.item.price === null
    ? null
    : formatPrice(props.item.price, props.item.currency, locale.value),
)
const shop = computed(() =>
  props.item.url && isHttpUrl(props.item.url) ? shopHost(props.item.url) : null,
)
</script>

<template>
  <article
    class="card gift-item relative h-full"
    :class="{ 'is-reserved': status === 'RESERVED', 'is-mine': status === 'RESERVED_BY_YOU' }"
    data-testid="gift-card"
  >
    <div class="flex gap-3">
      <ItemThumb :src="item.imageUrl" :muted="status === 'RESERVED'" />
      <div class="flex min-w-0 flex-1 flex-col gap-1">
        <h3 class="t-h3 text-base break-words" :class="{ 'line-clamp-2': to }">
          <RouterLink
            v-if="to"
            :to="to"
            class="text-text no-underline after:absolute after:inset-0 after:content-['']"
          >
            {{ item.name }}
          </RouterLink>
          <template v-else>{{ item.name }}</template>
        </h3>
        <div
          v-if="price || item.priority === 'MUST_HAVE'"
          class="flex flex-wrap items-center gap-2"
        >
          <span v-if="price" class="t-price">{{ price }}</span>
          <PriorityBadge v-if="item.priority === 'MUST_HAVE'" :priority="item.priority" />
        </div>
        <ReservationBadge class="mt-0.5" :status="status" :due-at="dueAt" />
      </div>
    </div>
    <p
      v-if="item.description"
      class="t-caption break-words"
      :class="to ? 'line-clamp-2' : 'whitespace-pre-line'"
    >
      {{ item.description }}
    </p>
    <div
      v-if="canReserve || (shop && status !== 'RESERVED')"
      class="mt-auto flex flex-wrap items-center gap-2"
    >
      <GiftActions
        v-if="canReserve"
        class="relative z-10 flex-1"
        :status="status"
        :name="item.name"
        @reserve="emit('reserve')"
        @ask="emit('ask')"
      />
      <a
        v-if="shop && status !== 'RESERVED'"
        :href="item.url!"
        target="_blank"
        rel="noopener noreferrer nofollow"
        class="btn btn-ghost btn-sm relative z-10 min-h-11"
        :aria-label="t('giver.item.openShopFor', { shop, name: item.name })"
      >
        <ExternalLink class="icon" aria-hidden="true" />{{ t('giver.item.openShop', { shop }) }}
      </a>
    </div>
  </article>
</template>
