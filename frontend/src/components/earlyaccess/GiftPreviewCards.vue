<script setup lang="ts">
import { Calendar, CircleCheck, Heart, Image, Lock, MessageCircle } from '@lucide/vue'
import { useI18n } from 'vue-i18n'

import { useLocale } from '@/composables/useLocale'
import { formatPrice } from '@/utils/money'

const { t } = useI18n()
const { locale } = useLocale()

const price = (amount: number) => formatPrice(amount, 'PLN', locale.value)
const dueDate = () => new Intl.DateTimeFormat(locale.value).format(new Date(2027, 2, 14))
</script>

<template>
  <!-- Decorative preview of a giver's list (design P3b desktop); hidden from assistive technology. -->
  <div class="flex -rotate-2 flex-col gap-3" aria-hidden="true" inert>
    <article class="card gift-item">
      <div class="flex gap-3">
        <div class="thumb"><Image class="icon icon-xl" /></div>
        <div class="flex flex-1 flex-col items-start gap-1">
          <h3 class="t-h3 text-base">{{ t('earlyAccess.preview.item1') }}</h3>
          <div class="flex items-center gap-2">
            <span class="t-price">{{ price(699) }}</span>
            <span class="badge badge-primary"
              ><Heart class="icon" />{{ t('earlyAccess.preview.mustHave') }}</span
            >
          </div>
          <span class="badge badge-success">{{ t('earlyAccess.preview.available') }}</span>
        </div>
      </div>
      <p class="t-caption">{{ t('earlyAccess.preview.note1') }}</p>
      <span class="btn btn-primary">{{ t('earlyAccess.preview.reserve') }}</span>
    </article>
    <article class="card gift-item is-reserved">
      <div class="flex gap-3">
        <div class="thumb bg-neutral-200 text-neutral-500"><Image class="icon icon-xl" /></div>
        <div class="flex flex-1 flex-col items-start gap-1">
          <h3 class="t-h3 text-base">{{ t('earlyAccess.preview.item2') }}</h3>
          <span class="t-price">{{ price(1349) }}</span>
          <span class="badge badge-neutral"
            ><Lock class="icon" />{{ t('earlyAccess.preview.reserved') }}</span
          >
        </div>
      </div>
      <span class="btn btn-secondary"
        ><MessageCircle class="icon" />{{ t('earlyAccess.preview.ask') }}</span
      >
    </article>
    <article class="card gift-item is-mine">
      <div class="flex gap-3">
        <div class="thumb"><Image class="icon icon-xl" /></div>
        <div class="flex flex-1 flex-col items-start gap-1">
          <h3 class="t-h3 text-base">{{ t('earlyAccess.preview.item3') }}</h3>
          <span class="t-price">{{ price(39.99) }}</span>
          <span class="badge badge-primary"
            ><CircleCheck class="icon" />{{ t('earlyAccess.preview.reservedByYou') }}</span
          >
          <span class="t-caption flex items-center gap-1"
            ><Calendar class="icon icon-sm" />{{
              t('earlyAccess.preview.due', { date: dueDate() })
            }}</span
          >
        </div>
      </div>
      <span class="btn btn-secondary">{{ t('earlyAccess.preview.manage') }}</span>
    </article>
  </div>
</template>
