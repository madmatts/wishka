<script setup lang="ts">
import { Calendar, Check, CircleCheck, Lock } from '@lucide/vue'
import { useI18n } from 'vue-i18n'

import type { ReservationStatus } from '@/types/giver'

/** Available, reserved (never by whom, D-7) or reserved by you. For givers and link visitors only. */
withDefaults(defineProps<{ status: ReservationStatus; dueAt?: string | null }>(), { dueAt: null })

const { t, d } = useI18n()
</script>

<template>
  <span class="flex flex-col items-start gap-1" data-testid="reservation-status">
    <span v-if="status === 'AVAILABLE'" class="badge badge-success">
      <Check class="icon" aria-hidden="true" />{{ t('giver.status.AVAILABLE') }}
    </span>
    <span v-else-if="status === 'RESERVED'" class="badge badge-neutral">
      <Lock class="icon" aria-hidden="true" />{{ t('giver.status.RESERVED') }}
    </span>
    <template v-else>
      <span class="badge badge-primary whitespace-normal">
        <CircleCheck class="icon" aria-hidden="true" />{{ t('giver.status.RESERVED_BY_YOU') }}
      </span>
      <span v-if="dueAt" class="t-caption flex items-center gap-1">
        <Calendar class="icon icon-sm" aria-hidden="true" />{{
          t('giver.status.due', {
            date: d(new Date(dueAt), { key: 'short', timeZone: 'Europe/Warsaw' }),
          })
        }}
      </span>
    </template>
  </span>
</template>
