<script setup lang="ts">
import { computed, onBeforeUnmount, ref, useTemplateRef, watch } from 'vue'
import { useI18n } from 'vue-i18n'

import ReservationDialogs from '@/components/reservations/ReservationDialogs.vue'
import GiftCard from '@/components/sharing/GiftCard.vue'
import ListHeading from '@/components/sharing/ListHeading.vue'
import SharedListProblem from '@/components/sharing/SharedListProblem.vue'
import { DESKTOP_QUERY, useMediaQuery } from '@/composables/useMediaQuery'
import { useSharedList } from '@/composables/useSharedList'
import { usePageStore } from '@/stores/page'

/** Someone else's list, giver view (design P5 giver-list). */
const props = defineProps<{ id: number }>()

const { t } = useI18n()
const page = usePageStore()
const isDesktop = useMediaQuery(DESKTOP_QUERY)
const dialogs = useTemplateRef('dialogs')
const { list, unavailable, failed, load } = useSharedList(() => props.id)
const onlyAvailable = ref(false)

// Desktop shows the list's name as the page heading; mobile has it next to the avatar.
watch(
  [list, isDesktop],
  ([current, desktop]) => page.setTitle(desktop && current ? current.name : t('nav.shared')),
  { immediate: true },
)
onBeforeUnmount(() => page.setTitle(null))

const available = computed(
  () => list.value?.items.filter((item) => item.reservation.status === 'AVAILABLE') ?? [],
)
/** The filter only makes sense once something is reserved. */
const filterable = computed(() => available.value.length !== (list.value?.items.length ?? 0))
const shown = computed(() =>
  filterable.value && onlyAvailable.value ? available.value : (list.value?.items ?? []),
)
</script>

<template>
  <SharedListProblem v-if="unavailable || failed" :unavailable="unavailable" @retry="load" />

  <div v-else-if="!list" class="flex flex-col gap-3" aria-busy="true">
    <span class="sr-only" role="status">{{ t('common.loading') }}</span>
    <div class="skeleton h-14 w-[70%]"></div>
    <div v-for="n in 3" :key="n" class="skeleton h-32 w-full"></div>
  </div>

  <template v-else>
    <div class="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
      <ListHeading :list="list" :with-title="!isDesktop" />
      <div v-if="filterable" class="flex gap-2" role="group" :aria-label="t('giver.filter.label')">
        <button
          type="button"
          class="chip min-h-11"
          :aria-pressed="!onlyAvailable"
          @click="onlyAvailable = false"
        >
          {{ t('giver.filter.all', { count: list.items.length }) }}
        </button>
        <button
          type="button"
          class="chip min-h-11"
          :aria-pressed="onlyAvailable"
          data-testid="filter-available"
          @click="onlyAvailable = true"
        >
          {{ t('giver.filter.available', { count: available.length }) }}
        </button>
      </div>
    </div>

    <p
      v-if="list.items.length === 0"
      class="t-body text-text-muted"
      data-testid="shared-list-empty"
    >
      {{ t('giver.list.empty') }}
    </p>
    <ul
      v-else
      class="m-0 grid list-none gap-3 p-0 lg:grid-cols-[repeat(auto-fill,minmax(20rem,1fr))] lg:gap-5"
    >
      <li v-for="item in shown" :key="item.id">
        <GiftCard
          :item="item"
          :status="item.reservation.status"
          :due-at="item.reservation.dueAt"
          :to="{ name: 'shared-item', params: { id: list.id, itemId: item.id } }"
          can-reserve
          @reserve="dialogs?.reserve(item)"
          @ask="dialogs?.ask(item)"
        />
      </li>
    </ul>
  </template>

  <ReservationDialogs
    v-if="list"
    ref="dialogs"
    :source="{ listId: id }"
    :owner-name="list.ownerName"
    :occasion-date="list.occasionDate"
    @changed="load"
  />
</template>
