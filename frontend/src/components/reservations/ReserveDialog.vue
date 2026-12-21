<script setup lang="ts">
import { ShieldCheck } from '@lucide/vue'
import { computed, ref } from 'vue'
import { useI18n } from 'vue-i18n'

import BaseDialog from '@/components/ui/BaseDialog.vue'
import { localDate } from '@/components/wishlists/occasion'
import type { GiftDetails } from '@/types/giver'
import { dueDateChoice } from './dueDate'
import GiftSummary from './GiftSummary.vue'

/** "Reserve this gift?" with the date until when it will be bought (design P6 reserve-sheet, D-37). */
const props = defineProps<{
  item: GiftDetails
  ownerName: string
  occasionDate: string | null
  busy: boolean
}>()
const emit = defineEmits<{ close: []; reserve: [dueDate: string] }>()

const { t, d } = useI18n()
const choice = dueDateChoice(props.occasionDate)
const dueDate = ref(choice.initial)
const custom = ref(false)
const invalid = ref(false)

const isOccasion = computed(() => !custom.value && dueDate.value === choice.occasion)
const isWeek = computed(() => !custom.value && dueDate.value === choice.week)

function choose(date: string): void {
  dueDate.value = date
  custom.value = false
  invalid.value = false
}

function submit(): void {
  invalid.value = !dueDate.value || dueDate.value < choice.min || dueDate.value > choice.max
  if (!invalid.value) {
    emit('reserve', dueDate.value)
  }
}
</script>

<template>
  <BaseDialog :title="t('reservations.reserve.title')" @close="emit('close')">
    <GiftSummary v-bind="item" />
    <form class="flex flex-col gap-4" novalidate @submit.prevent="submit">
      <fieldset class="m-0 flex min-w-0 flex-col gap-2 border-0 p-0">
        <legend class="label mb-2">{{ t('reservations.reserve.until') }}</legend>
        <div class="flex flex-wrap gap-2">
          <button
            v-if="choice.occasion"
            type="button"
            class="chip min-h-11"
            :aria-pressed="isOccasion"
            data-testid="due-occasion"
            @click="choose(choice.occasion)"
          >
            {{
              t('reservations.reserve.onOccasion', {
                date: d(localDate(choice.occasion), 'dayMonth'),
              })
            }}
          </button>
          <button
            v-if="choice.week"
            type="button"
            class="chip min-h-11"
            :aria-pressed="isWeek"
            data-testid="due-week"
            @click="choose(choice.week)"
          >
            {{ t('reservations.reserve.inAWeek') }}
          </button>
          <button
            type="button"
            class="chip min-h-11"
            :aria-pressed="custom"
            data-testid="due-custom"
            @click="custom = true"
          >
            {{ t('reservations.reserve.otherDate') }}
          </button>
        </div>
        <label class="sr-only" for="due-date">{{ t('reservations.dueDate') }}</label>
        <input
          id="due-date"
          v-model="dueDate"
          class="input"
          :class="{ 'is-error': invalid }"
          type="date"
          required
          :min="choice.min"
          :max="choice.max"
          :aria-invalid="invalid ? 'true' : undefined"
          aria-describedby="due-hint"
          @input="custom = true"
        />
        <span v-if="invalid" class="error-text" role="alert">
          {{
            t('reservations.dateRange', {
              from: d(localDate(choice.min), 'short'),
              to: d(localDate(choice.max), 'short'),
            })
          }}
        </span>
        <span id="due-hint" class="hint">
          {{ t('reservations.reserve.hint') }}
          <template v-if="choice.occasion && custom">
            {{ t('reservations.reserve.latest', { date: d(localDate(choice.occasion), 'short') }) }}
          </template>
        </span>
      </fieldset>
      <p class="t-caption flex gap-2">
        <ShieldCheck class="icon icon-sm shrink-0" aria-hidden="true" />
        {{ t('reservations.reserve.secret', { name: ownerName }) }}
      </p>
      <button type="submit" class="btn btn-primary btn-lg btn-block" :disabled="busy">
        {{ t('reservations.reserve.submit') }}
      </button>
    </form>
  </BaseDialog>
</template>
