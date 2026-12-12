<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'

import type { Occasion } from '@/types/api'
import { daysUntil, localDate, occasionIcon } from './occasion'

/**
 * "Boże Narodzenie · 24.12.2027" plus "za 392 dni" (design P3 lists). The owner's own label replaces the occasion
 * name; with neither occasion nor date the badge says "No occasion".
 */
const props = withDefaults(
  defineProps<{
    occasion: Occasion | null
    label: string | null
    date: string | null
    /** Appended to the countdown caption, e.g. the item count. */
    extra?: string
  }>(),
  { extra: undefined },
)

const { t, d } = useI18n()

const name = computed(() => {
  if (props.label) {
    return props.label
  }
  if (props.occasion) {
    return t(`lists.occasion.${props.occasion}`)
  }
  return props.date ? null : t('lists.occasion.none')
})

const text = computed(() =>
  [name.value, props.date ? d(localDate(props.date), 'short') : null].filter(Boolean).join(' · '),
)

const countdown = computed(() => {
  if (!props.date) {
    return null
  }
  const days = daysUntil(props.date)
  if (days < 0) {
    return t('lists.days.past')
  }
  if (days === 0) {
    return t('lists.days.today')
  }
  return days === 1 ? t('lists.days.tomorrow') : t('lists.days.in', { count: days }, days)
})

const caption = computed(() => [countdown.value, props.extra].filter(Boolean).join(' · '))
</script>

<template>
  <div class="flex flex-wrap items-center gap-2">
    <span class="badge badge-accent">
      <component :is="occasionIcon(occasion)" class="icon" aria-hidden="true" />{{ text }}
    </span>
    <span v-if="caption" class="t-caption">{{ caption }}</span>
  </div>
</template>
