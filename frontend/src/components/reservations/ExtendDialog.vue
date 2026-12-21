<script setup lang="ts">
import { ref } from 'vue'
import { useI18n } from 'vue-i18n'

import BaseDialog from '@/components/ui/BaseDialog.vue'
import { localDate } from '@/components/wishlists/occasion'
import type { MyReservation } from '@/types/reservations'
import { inDays, inOneYear } from './dueDate'
import GiftSummary from './GiftSummary.vue'

/** A new due date for a reservation (design P6 myres-extend). */
const props = defineProps<{
  reservation: MyReservation
  occasionDate: string | null
  busy: boolean
}>()
const emit = defineEmits<{ close: []; extend: [dueDate: string] }>()

const { t, d } = useI18n()
const min = inDays(0)
const year = inOneYear()
const max = props.occasionDate && props.occasionDate > year ? props.occasionDate : year
const dueDate = ref(props.reservation.dueDate)
const invalid = ref(false)

function submit(): void {
  invalid.value = !dueDate.value || dueDate.value < min || dueDate.value > max
  if (!invalid.value) {
    emit('extend', dueDate.value)
  }
}
</script>

<template>
  <BaseDialog :title="t('reservations.extend.title')" @close="emit('close')">
    <GiftSummary
      :name="reservation.itemName"
      :image-url="reservation.imageUrl"
      :price="reservation.price"
      :currency="reservation.currency"
    />
    <form class="flex flex-col gap-4" novalidate @submit.prevent="submit">
      <div class="field">
        <label class="label" for="extend-date">{{ t('reservations.dueDate') }}</label>
        <input
          id="extend-date"
          v-model="dueDate"
          class="input"
          :class="{ 'is-error': invalid }"
          type="date"
          required
          :min="min"
          :max="max"
          :aria-invalid="invalid ? 'true' : undefined"
        />
        <span v-if="invalid" class="error-text" role="alert">
          {{
            t('reservations.dateRange', {
              from: d(localDate(min), 'short'),
              to: d(localDate(max), 'short'),
            })
          }}
        </span>
      </div>
      <button
        type="submit"
        class="btn btn-primary btn-lg btn-block"
        :disabled="busy || dueDate === reservation.dueDate"
      >
        {{
          dueDate
            ? t('reservations.extend.submit', { date: d(localDate(dueDate), 'short') })
            : t('reservations.actions.extend')
        }}
      </button>
    </form>
  </BaseDialog>
</template>
