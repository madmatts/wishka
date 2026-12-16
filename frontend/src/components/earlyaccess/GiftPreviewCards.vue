<script setup lang="ts">
import { Calendar, CircleCheck, ExternalLink, Heart, Lock, MessageCircle } from '@lucide/vue'
import { useI18n } from 'vue-i18n'

import eReaderPhoto from '@/assets/earlyaccess/e-reader.webp'
import headphonesPhoto from '@/assets/earlyaccess/headphones.webp'
import puzzlePhoto from '@/assets/earlyaccess/puzzle.webp'
import { useLocale } from '@/composables/useLocale'
import { formatPrice } from '@/utils/money'

const { t } = useI18n()
const { locale } = useLocale()

const ITEM_COUNT = 8
const price = (amount: number) => formatPrice(amount, 'PLN', locale.value)
const occasionDate = () => new Intl.DateTimeFormat(locale.value).format(new Date(2027, 2, 14))
</script>

<template>
  <!-- Decorative giver's view of a list, shown inside the phone mockup (design P3b desktop).
       Brand-free names and CC0 sample photos (see assets/earlyaccess/SOURCES.md). -->
  <div class="flex origin-top scale-[.94] flex-col gap-3">
    <div class="flex items-center gap-3 px-0.5 pt-1 pb-0.5">
      <span class="avatar">{{ t('earlyAccess.preview.listInitials') }}</span>
      <div class="flex flex-col">
        <span class="t-label">{{ t('earlyAccess.preview.listTitle') }}</span>
        <span class="t-caption text-xs">{{
          t('earlyAccess.preview.listMeta', { date: occasionDate(), count: ITEM_COUNT }, ITEM_COUNT)
        }}</span>
      </div>
    </div>
    <article class="card gift-item">
      <div class="flex gap-3">
        <div class="thumb"><img :src="eReaderPhoto" alt="" class="size-full object-cover" /></div>
        <div class="flex min-w-0 flex-1 flex-col items-start gap-1">
          <h3 class="t-h3 line-clamp-2 text-base">{{ t('earlyAccess.preview.item1') }}</h3>
          <div class="flex flex-wrap items-center gap-2">
            <span class="t-price">{{ price(699) }}</span>
            <span class="badge badge-primary"
              ><Heart class="icon" />{{ t('earlyAccess.preview.mustHave') }}</span
            >
          </div>
          <span class="badge badge-success">{{ t('earlyAccess.preview.available') }}</span>
        </div>
      </div>
      <p class="t-caption line-clamp-2">{{ t('earlyAccess.preview.note1') }}</p>
      <div class="flex items-center gap-2">
        <span class="btn btn-primary flex-1">{{ t('earlyAccess.preview.reserve') }}</span>
        <span class="btn btn-ghost btn-icon"><ExternalLink class="icon" /></span>
      </div>
    </article>
    <article class="card gift-item is-reserved">
      <div class="flex gap-3">
        <div class="thumb">
          <img :src="headphonesPhoto" alt="" class="size-full object-cover" />
        </div>
        <div class="flex min-w-0 flex-1 flex-col items-start gap-1">
          <h3 class="t-h3 line-clamp-2 text-base">{{ t('earlyAccess.preview.item2') }}</h3>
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
        <div class="thumb"><img :src="puzzlePhoto" alt="" class="size-full object-cover" /></div>
        <div class="flex min-w-0 flex-1 flex-col items-start gap-1">
          <h3 class="t-h3 line-clamp-2 text-base">{{ t('earlyAccess.preview.item3') }}</h3>
          <span class="t-price">{{ price(39.99) }}</span>
          <span class="badge badge-primary whitespace-normal"
            ><CircleCheck class="icon" />{{ t('earlyAccess.preview.reservedByYou') }}</span
          >
          <span class="t-caption flex items-center gap-1"
            ><Calendar class="icon icon-sm" />{{
              t('earlyAccess.preview.due', { date: occasionDate() })
            }}</span
          >
        </div>
      </div>
      <div class="flex items-center gap-2">
        <span class="btn btn-secondary flex-1">{{ t('earlyAccess.preview.manage') }}</span>
        <span class="btn btn-ghost btn-icon"><ExternalLink class="icon" /></span>
      </div>
    </article>
  </div>
</template>
