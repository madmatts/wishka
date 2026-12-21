<script setup lang="ts">
import { MessageCircle } from '@lucide/vue'
import { useI18n } from 'vue-i18n'

import type { ReservationStatus } from '@/types/giver'

/** The one thing a giver can do with a gift right now: reserve it, ask who reserved it, or manage their reservation. */
defineProps<{ status: ReservationStatus; name: string }>()
const emit = defineEmits<{ reserve: []; ask: [] }>()

const { t } = useI18n()
</script>

<template>
  <button
    v-if="status === 'AVAILABLE'"
    type="button"
    class="btn btn-primary"
    :aria-label="t('reservations.reserve.submitFor', { name })"
    data-testid="reserve"
    @click="emit('reserve')"
  >
    {{ t('reservations.reserve.submit') }}
  </button>
  <button
    v-else-if="status === 'RESERVED'"
    type="button"
    class="btn btn-secondary"
    :aria-label="t('reservations.ask.titleFor', { name })"
    data-testid="ask"
    @click="emit('ask')"
  >
    <MessageCircle class="icon" aria-hidden="true" />{{ t('reservations.ask.title') }}
  </button>
  <RouterLink
    v-else
    :to="{ name: 'reservations' }"
    class="btn btn-secondary"
    :aria-label="t('reservations.manageFor', { name })"
    data-testid="manage"
  >
    {{ t('reservations.manage') }}
  </RouterLink>
</template>
