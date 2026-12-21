<script setup lang="ts">
import {
  CircleCheck,
  CircleX,
  Clock,
  ExternalLink,
  Info,
  ShoppingBag,
  TriangleAlert,
} from '@lucide/vue'
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'

import ItemThumb from '@/components/items/ItemThumb.vue'
import { daysUntil, localDate } from '@/components/wishlists/occasion'
import type { MyReservation } from '@/types/reservations'
import { formatPrice } from '@/utils/money'
import { isHttpUrl, shopHost } from '@/utils/shop'

/** One of my reservations (design P6 myres): state, what the owner changed, and what I can do. */
const props = defineProps<{
  reservation: MyReservation
  ownerName: string
  listName: string | null
  busy: boolean
}>()
const emit = defineEmits<{ bought: []; extend: []; cancel: [] }>()

const { t, d, locale } = useI18n()
const active = computed(() => props.reservation.status === 'CONFIRMED')
const daysLeft = computed(() => daysUntil(props.reservation.dueDate))
const dueSoon = computed(() => active.value && daysLeft.value <= 1)
const due = computed(() => d(localDate(props.reservation.dueDate), 'short'))
const caption = computed(() =>
  [props.listName, t('reservations.buyBy', { date: due.value })].filter(Boolean).join(' · '),
)
const shop = computed(() =>
  props.reservation.url && isHttpUrl(props.reservation.url)
    ? shopHost(props.reservation.url)
    : null,
)

function money(amount: number | null, currency: string): string {
  return amount === null
    ? t('reservations.changed.noPrice')
    : formatPrice(amount, currency, locale.value)
}

const price = computed(() =>
  props.reservation.price === null
    ? null
    : formatPrice(props.reservation.price, props.reservation.currency, locale.value),
)

const changes = computed(() => {
  const { changes: change, price: newPrice, currency, itemName } = props.reservation
  if (!change) {
    return []
  }
  const lines: string[] = []
  if (change.previousName) {
    lines.push(t('reservations.changed.name', { from: change.previousName, to: itemName }))
  }
  if (change.priceChanged) {
    lines.push(
      t('reservations.changed.price', {
        from: money(change.previousPrice, change.previousCurrency),
        to: money(newPrice, currency),
      }),
    )
  }
  if (change.linkChanged) {
    lines.push(t('reservations.changed.link'))
  }
  if (change.descriptionChanged) {
    lines.push(t('reservations.changed.description'))
  }
  return lines
})
</script>

<template>
  <article
    class="card flex flex-col gap-3 p-4"
    :class="{ 'border-warning-600 border-2': dueSoon }"
    data-testid="reservation"
  >
    <div class="flex gap-3">
      <ItemThumb :src="reservation.imageUrl" :muted="!active" />
      <div class="flex min-w-0 flex-1 flex-col gap-1">
        <h3 class="t-h3 text-base break-words">{{ reservation.itemName }}</h3>
        <span v-if="price" class="t-price">{{ price }}</span>
        <span class="t-caption">{{ caption }}</span>
        <div class="flex flex-wrap gap-1">
          <template v-if="active">
            <span class="badge badge-primary">
              <CircleCheck class="icon" aria-hidden="true" />{{ t('reservations.status.active') }}
            </span>
            <span v-if="dueSoon" class="badge badge-warning">
              <Clock class="icon" aria-hidden="true" />{{
                daysLeft === 1 ? t('reservations.oneDayLeft') : t('reservations.lastDay')
              }}
            </span>
          </template>
          <span v-else-if="reservation.status === 'FULFILLED'" class="badge badge-success">
            <ShoppingBag class="icon" aria-hidden="true" />{{ t('reservations.status.bought') }}
          </span>
          <span v-else class="badge badge-neutral">{{ t('reservations.status.ended') }}</span>
        </div>
      </div>
    </div>

    <div v-if="changes.length" class="banner banner-info" data-testid="owner-changes">
      <Info class="icon" aria-hidden="true" />
      <div>
        <strong>{{ t('reservations.changed.title') }}</strong>
        <p v-for="line in changes" :key="line" class="break-words">{{ line }}</p>
      </div>
    </div>
    <div v-else-if="reservation.ownerAction === 'BOUGHT'" class="banner banner-warning">
      <TriangleAlert class="icon" aria-hidden="true" />
      <div>
        <strong>{{ t('reservations.ownerBought.title') }}</strong>
        <p>{{ t('reservations.ownerBought.text', { name: ownerName }) }}</p>
      </div>
    </div>
    <div v-else-if="reservation.ownerAction === 'DELETED'" class="banner banner-info">
      <Info class="icon" aria-hidden="true" />
      <div>
        <strong>{{ t('reservations.ownerDeleted.title') }}</strong>
        <p>{{ t('reservations.ownerDeleted.text', { name: ownerName }) }}</p>
      </div>
    </div>
    <div v-else-if="reservation.status === 'EXPIRED'" class="banner banner-danger">
      <CircleX class="icon" aria-hidden="true" />
      <div>
        <strong>{{ t('reservations.expired.title') }}</strong>
        <p>{{ t('reservations.expired.text', { date: due }) }}</p>
      </div>
    </div>

    <div v-if="active || reservation.cancellable" class="flex flex-wrap gap-2">
      <template v-if="active">
        <button
          type="button"
          class="btn btn-primary btn-sm min-h-11"
          :disabled="busy"
          data-testid="bought"
          @click="emit('bought')"
        >
          {{ t('reservations.actions.bought') }}
        </button>
        <button
          type="button"
          class="btn btn-secondary btn-sm min-h-11"
          :disabled="busy"
          data-testid="extend"
          @click="emit('extend')"
        >
          {{ t('reservations.actions.extend') }}
        </button>
      </template>
      <button
        type="button"
        class="btn btn-ghost btn-sm min-h-11"
        :disabled="busy"
        data-testid="cancel"
        @click="emit('cancel')"
      >
        {{ active ? t('common.cancel') : t('reservations.cancel.confirm') }}
      </button>
      <a
        v-if="shop"
        :href="reservation.url!"
        target="_blank"
        rel="noopener noreferrer nofollow"
        class="btn btn-ghost btn-sm min-h-11"
        :aria-label="t('giver.item.openShopFor', { shop, name: reservation.itemName })"
      >
        <ExternalLink class="icon" aria-hidden="true" />{{ t('giver.item.openShop', { shop }) }}
      </a>
    </div>
  </article>
</template>
