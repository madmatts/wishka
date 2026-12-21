<script setup lang="ts">
import { BookmarkCheck, RefreshCw, TriangleAlert } from '@lucide/vue'
import { computed, onMounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'

import { ApiError } from '@/api/problem'
import { reservationsApi } from '@/api/reservations'
import ExtendDialog from '@/components/reservations/ExtendDialog.vue'
import ReservationCard from '@/components/reservations/ReservationCard.vue'
import BaseDialog from '@/components/ui/BaseDialog.vue'
import UserAvatar from '@/components/ui/UserAvatar.vue'
import OccasionBadge from '@/components/wishlists/OccasionBadge.vue'
import { localDate } from '@/components/wishlists/occasion'
import { useApiErrorToast } from '@/composables/useApiErrorToast'
import { useReservationsStore } from '@/stores/reservations'
import { useToastStore } from '@/stores/toast'
import type { MyReservation, MyReservations, ReservationGroup } from '@/types/reservations'

/** "My reservations" (design P6 myres): what I'm going to buy for others, grouped by person and list. */
type Tab = 'active' | 'ended'
interface Selected {
  group: ReservationGroup
  reservation: MyReservation
}

const { t, d } = useI18n()
const store = useReservationsStore()
const toast = useToastStore()
const { showError } = useApiErrorToast()

const data = ref<MyReservations | null>(null)
const failed = ref(false)
const busy = ref(false)
const tab = ref<Tab>('active')
const extending = ref<Selected | null>(null)
const cancelling = ref<Selected | null>(null)

const groups = computed(() => data.value?.[tab.value] ?? [])
const empty = computed(() => data.value?.activeCount === 0 && data.value.endedCount === 0)

async function load(): Promise<void> {
  failed.value = false
  try {
    data.value = await reservationsApi.list()
    store.setCount(data.value.activeCount)
  } catch {
    failed.value = true
  }
}
onMounted(load)
watch(() => store.changes, load)

/** Runs a change and reloads; also after "already ended" (404), because then the page is out of date. */
async function change(
  action: () => Promise<void>,
  doneKey: string,
  params: Record<string, unknown> = {},
): Promise<void> {
  busy.value = true
  try {
    await action()
    toast.show('success', doneKey, params)
  } catch (error) {
    showError(error)
    if (!(error instanceof ApiError && error.status === 404)) {
      return
    }
  } finally {
    busy.value = false
  }
  extending.value = null
  cancelling.value = null
  await load()
}

const markBought = (reservation: MyReservation) =>
  change(() => reservationsApi.markBought(reservation.id), 'reservations.boughtDone')

const extend = (reservation: MyReservation, dueDate: string) =>
  change(() => reservationsApi.changeDueDate(reservation.id, dueDate), 'reservations.extend.done', {
    date: d(localDate(dueDate), 'short'),
  })

const cancel = (reservation: MyReservation) =>
  change(() => reservationsApi.cancel(reservation.id), 'reservations.cancel.done')
</script>

<template>
  <div v-if="failed" class="banner banner-danger" role="alert">
    <TriangleAlert class="icon" aria-hidden="true" />
    <div class="flex-1">
      <strong>{{ t('reservations.errorTitle') }}</strong>
      <p>{{ t('lists.overview.errorText') }}</p>
      <div class="actions">
        <button type="button" class="btn btn-secondary" @click="load">
          <RefreshCw class="icon" aria-hidden="true" />{{ t('lists.overview.retry') }}
        </button>
      </div>
    </div>
  </div>

  <div v-else-if="!data" class="flex flex-col gap-3" aria-busy="true">
    <span class="sr-only" role="status">{{ t('common.loading') }}</span>
    <div v-for="n in 3" :key="n" class="skeleton h-32 w-full"></div>
  </div>

  <div v-else-if="empty" class="empty my-auto" data-testid="reservations-empty">
    <div class="empty-art bg-accent-100 text-accent-700" aria-hidden="true">
      <BookmarkCheck class="icon icon-xl" />
    </div>
    <h2 class="t-h2">{{ t('reservations.empty.title') }}</h2>
    <p class="t-body text-text-muted max-w-80">{{ t('reservations.empty.text') }}</p>
    <RouterLink :to="{ name: 'shared' }" class="btn btn-primary btn-lg mt-2">
      {{ t('reservations.empty.action') }}
    </RouterLink>
  </div>

  <template v-else>
    <div class="tabs" role="tablist" :aria-label="t('nav.reservations')">
      <button
        type="button"
        class="tab"
        role="tab"
        :aria-selected="tab === 'active'"
        @click="tab = 'active'"
      >
        {{ t('reservations.tabs.active', { count: data.activeCount }) }}
      </button>
      <button
        type="button"
        class="tab"
        role="tab"
        :aria-selected="tab === 'ended'"
        data-testid="tab-ended"
        @click="tab = 'ended'"
      >
        {{ t('reservations.tabs.ended', { count: data.endedCount }) }}
      </button>
    </div>

    <p v-if="groups.length === 0" class="t-body text-text-muted">
      {{ tab === 'active' ? t('reservations.noneActive') : t('reservations.noneEnded') }}
    </p>
    <div class="flex flex-col gap-6 lg:grid lg:grid-cols-2 lg:items-start lg:gap-8">
      <section
        v-for="(group, index) in groups"
        :key="`${tab}-${index}`"
        class="flex min-w-0 flex-col gap-3"
        :aria-labelledby="`reservations-${index}`"
        data-testid="reservation-group"
      >
        <header class="flex items-center gap-3">
          <UserAvatar :name="group.ownerName" />
          <span class="flex min-w-0 flex-col">
            <h2 :id="`reservations-${index}`" class="t-h3 break-words">{{ group.ownerName }}</h2>
            <OccasionBadge
              v-if="group.occasion || group.occasionLabel || group.occasionDate"
              :occasion="group.occasion"
              :label="group.occasionLabel"
              :date="group.occasionDate"
            />
          </span>
        </header>
        <ReservationCard
          v-for="reservation in group.reservations"
          :key="reservation.id"
          :reservation="reservation"
          :owner-name="group.ownerName"
          :list-name="group.listName"
          :busy="busy"
          @bought="markBought(reservation)"
          @extend="extending = { group, reservation }"
          @cancel="cancelling = { group, reservation }"
        />
      </section>
    </div>

    <ExtendDialog
      v-if="extending"
      :reservation="extending.reservation"
      :occasion-date="extending.group.occasionDate"
      :busy="busy"
      @close="extending = null"
      @extend="extend(extending.reservation, $event)"
    />
    <BaseDialog
      v-if="cancelling"
      :title="t('reservations.cancel.title')"
      @close="cancelling = null"
    >
      <p class="t-body text-text-muted">
        {{ t('reservations.cancel.text', { name: cancelling.group.ownerName }) }}
      </p>
      <div class="flex flex-col gap-2">
        <button
          type="button"
          class="btn btn-danger btn-lg btn-block"
          :disabled="busy"
          data-testid="confirm-cancel"
          @click="cancel(cancelling.reservation)"
        >
          {{ t('reservations.cancel.confirm') }}
        </button>
        <button type="button" class="btn btn-ghost btn-block" @click="cancelling = null">
          {{ t('reservations.cancel.keep') }}
        </button>
      </div>
    </BaseDialog>
  </template>
</template>
