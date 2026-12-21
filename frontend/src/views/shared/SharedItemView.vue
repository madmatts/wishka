<script setup lang="ts">
import { ExternalLink } from '@lucide/vue'
import { computed, onBeforeUnmount, useTemplateRef, watch } from 'vue'
import { useI18n } from 'vue-i18n'

import ItemThumb from '@/components/items/ItemThumb.vue'
import PriorityBadge from '@/components/items/PriorityBadge.vue'
import GiftActions from '@/components/reservations/GiftActions.vue'
import ReservationDialogs from '@/components/reservations/ReservationDialogs.vue'
import ReservationBadge from '@/components/sharing/ReservationBadge.vue'
import SharedListProblem from '@/components/sharing/SharedListProblem.vue'
import { DESKTOP_QUERY, useMediaQuery } from '@/composables/useMediaQuery'
import { useSharedList } from '@/composables/useSharedList'
import { usePageStore } from '@/stores/page'
import { formatPrice } from '@/utils/money'
import { isHttpUrl, shopHost } from '@/utils/shop'

/** One item on someone else's list, giver view (design P5 giver-item-detail). */
const props = defineProps<{ id: number; itemId: number }>()

const { t, locale } = useI18n()
const page = usePageStore()
const isDesktop = useMediaQuery(DESKTOP_QUERY)
const dialogs = useTemplateRef('dialogs')
const { list, unavailable, failed, load } = useSharedList(() => props.id)

const item = computed(() => list.value?.items.find((entry) => entry.id === props.itemId) ?? null)
const price = computed(() =>
  item.value?.price == null
    ? null
    : formatPrice(item.value.price, item.value.currency, locale.value),
)
const shop = computed(() =>
  item.value?.url && isHttpUrl(item.value.url) ? shopHost(item.value.url) : null,
)

// Desktop shows the item's name as the page heading; mobile keeps the list's name in its top bar.
watch(
  [list, item, isDesktop],
  ([currentList, currentItem, desktop]) =>
    page.setTitle((desktop ? currentItem?.name : null) ?? currentList?.name ?? null),
  { immediate: true },
)
onBeforeUnmount(() => page.setTitle(null))
</script>

<template>
  <SharedListProblem v-if="unavailable || failed" :unavailable="unavailable" @retry="load" />

  <div v-else-if="!list" class="flex flex-col gap-4" aria-busy="true">
    <span class="sr-only" role="status">{{ t('common.loading') }}</span>
    <div class="skeleton aspect-4/3 w-full rounded-md lg:max-w-120"></div>
    <div class="skeleton h-6 w-[70%]"></div>
  </div>

  <div v-else-if="!item" class="empty my-auto" data-testid="shared-item-gone">
    <h2 class="t-h2">{{ t('giver.item.goneTitle') }}</h2>
    <p class="t-body text-text-muted max-w-80">{{ t('giver.item.goneText') }}</p>
    <RouterLink :to="{ name: 'shared-list', params: { id } }" class="btn btn-secondary btn-lg mt-2">
      {{ t('giver.item.backToList') }}
    </RouterLink>
  </div>

  <div
    v-else
    class="flex flex-col gap-4 pb-8 lg:grid lg:grid-cols-[30rem_minmax(0,35rem)] lg:items-start lg:gap-10"
  >
    <ItemThumb :src="item.imageUrl" large :muted="item.reservation.status === 'RESERVED'" />
    <div class="section-card">
      <div class="flex flex-col gap-2">
        <h2 v-if="!isDesktop" class="t-h2 break-words">{{ item.name }}</h2>
        <div
          v-if="price || item.priority === 'MUST_HAVE'"
          class="flex flex-wrap items-center gap-2"
        >
          <span v-if="price" class="t-price text-xl">{{ price }}</span>
          <PriorityBadge v-if="item.priority === 'MUST_HAVE'" :priority="item.priority" />
        </div>
        <ReservationBadge :status="item.reservation.status" :due-at="item.reservation.dueAt" />
      </div>
      <section v-if="item.description" class="flex flex-col gap-1">
        <h3 class="t-label">{{ t('giver.item.description', { name: list.ownerName }) }}</h3>
        <p class="t-body break-words whitespace-pre-line">{{ item.description }}</p>
      </section>
      <a
        v-if="shop"
        :href="item.url!"
        target="_blank"
        rel="noopener noreferrer nofollow"
        class="btn btn-secondary btn-block"
      >
        <ExternalLink class="icon" aria-hidden="true" />{{ t('giver.item.openShop', { shop }) }}
      </a>
      <GiftActions
        class="btn-lg btn-block"
        :status="item.reservation.status"
        :name="item.name"
        @reserve="dialogs?.reserve(item)"
        @ask="dialogs?.ask(item)"
      />
    </div>
  </div>

  <ReservationDialogs
    v-if="list"
    ref="dialogs"
    :source="{ listId: id }"
    :owner-name="list.ownerName"
    :occasion-date="list.occasionDate"
    @changed="load"
  />
</template>
