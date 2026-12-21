<script setup lang="ts">
import { BookmarkCheck, ChevronRight, Heart, RefreshCw, TriangleAlert } from '@lucide/vue'
import { computed, onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'

import { reservationsApi } from '@/api/reservations'
import { sharedListsApi } from '@/api/sharing'
import UserAvatar from '@/components/ui/UserAvatar.vue'
import OccasionBadge from '@/components/wishlists/OccasionBadge.vue'
import { localDate } from '@/components/wishlists/occasion'
import { useReservationsStore } from '@/stores/reservations'
import { useSharedListsStore } from '@/stores/sharedLists'
import type { GiverOwner } from '@/types/giver'
import type { MyReservations } from '@/types/reservations'

/** "Shared with me" (design P5 shared): other people's lists, grouped by person. */
const { t, d } = useI18n()
const store = useSharedListsStore()
const reservationsStore = useReservationsStore()

const owners = ref<GiverOwner[]>([])
const loading = ref(true)
const failed = ref(false)
const reservations = ref<MyReservations | null>(null)
/** Sorted by due date, so the first one is the most urgent. */
const nextDue = computed(() => reservations.value?.active[0]?.reservations[0]?.dueDate ?? null)

async function load(): Promise<void> {
  loading.value = true
  failed.value = false
  try {
    owners.value = (await sharedListsApi.list()).owners
    store.setCount(owners.value.reduce((sum, owner) => sum + owner.lists.length, 0))
  } catch {
    failed.value = true
  } finally {
    loading.value = false
  }
}

/** The "My reservations" card is an extra: without it the page still works. */
async function loadReservations(): Promise<void> {
  try {
    reservations.value = await reservationsApi.list()
    reservationsStore.setCount(reservations.value.activeCount)
  } catch {
    reservations.value = null
  }
}
onMounted(() => Promise.all([load(), loadReservations()]))
</script>

<template>
  <RouterLink
    v-if="reservations && nextDue"
    :to="{ name: 'reservations' }"
    class="card text-text flex items-center gap-3 px-3.5 py-3 no-underline"
    data-testid="my-reservations"
  >
    <span class="thumb bg-primary-50 text-primary-700 size-10" aria-hidden="true">
      <BookmarkCheck class="icon" />
    </span>
    <span class="flex min-w-0 flex-1 flex-col">
      <span class="t-label">{{ t('nav.reservations') }}</span>
      <span class="t-caption">
        {{
          t(
            'reservations.summary',
            { count: reservations.activeCount, date: d(localDate(nextDue), 'short') },
            reservations.activeCount,
          )
        }}
      </span>
    </span>
    <ChevronRight class="icon" aria-hidden="true" />
  </RouterLink>

  <div v-if="loading" class="flex flex-col gap-4 lg:grid lg:grid-cols-2 lg:gap-6" aria-busy="true">
    <span class="sr-only" role="status">{{ t('common.loading') }}</span>
    <div v-for="n in 2" :key="n" class="card flex flex-col gap-3 px-4 py-3">
      <div class="skeleton h-10 w-[60%]"></div>
      <div class="skeleton h-14 w-full"></div>
      <div class="skeleton h-14 w-full"></div>
    </div>
  </div>

  <div v-else-if="failed" class="banner banner-danger" role="alert">
    <TriangleAlert class="icon" aria-hidden="true" />
    <div class="flex-1">
      <strong>{{ t('giver.overview.errorTitle') }}</strong>
      <p>{{ t('lists.overview.errorText') }}</p>
      <div class="actions">
        <button type="button" class="btn btn-secondary" @click="load">
          <RefreshCw class="icon" aria-hidden="true" />{{ t('lists.overview.retry') }}
        </button>
      </div>
    </div>
  </div>

  <div v-else-if="owners.length === 0" class="empty my-auto" data-testid="shared-empty">
    <div class="empty-art bg-neutral-100 text-neutral-600" aria-hidden="true">
      <Heart class="icon icon-xl" />
    </div>
    <h2 class="t-h2">{{ t('giver.overview.emptyTitle') }}</h2>
    <p class="t-body text-text-muted max-w-80">{{ t('giver.overview.emptyText') }}</p>
  </div>

  <div v-else class="flex flex-col gap-4 lg:grid lg:grid-cols-2 lg:items-start lg:gap-6">
    <section
      v-for="(owner, index) in owners"
      :key="index"
      class="card flex flex-col px-4 py-3"
      :aria-labelledby="`shared-owner-${index}`"
      data-testid="shared-owner"
    >
      <header class="border-border flex items-center gap-3 border-b pb-2">
        <UserAvatar :name="owner.displayName" />
        <span class="flex min-w-0 flex-col">
          <h2 :id="`shared-owner-${index}`" class="t-h3 text-base break-words">
            {{ owner.displayName }}
          </h2>
          <span class="t-caption">
            {{
              t('giver.overview.circles', { names: owner.circles.join(', ') }, owner.circles.length)
            }}
          </span>
        </span>
      </header>
      <div class="rows">
        <RouterLink
          v-for="list in owner.lists"
          :key="list.id"
          :to="{ name: 'shared-list', params: { id: list.id } }"
          class="row-item px-1"
          data-testid="shared-list"
        >
          <span class="flex min-w-0 flex-1 flex-col gap-1">
            <span class="t-label text-base break-words">{{ list.name }}</span>
            <OccasionBadge
              :occasion="list.occasion"
              :label="list.occasionLabel"
              :date="list.occasionDate"
              :extra="t('lists.overview.itemCount', { count: list.itemCount }, list.itemCount)"
            />
          </span>
          <ChevronRight class="icon" aria-hidden="true" />
        </RouterLink>
      </div>
    </section>
  </div>
</template>
