<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'

import ItemThumb from '@/components/items/ItemThumb.vue'
import { formatPrice } from '@/utils/money'

/** Which gift a reservation dialog is about. */
const props = defineProps<{
  name: string
  imageUrl: string | null
  price: number | null
  currency: string
}>()

const { locale } = useI18n()
const priceText = computed(() =>
  props.price === null ? null : formatPrice(props.price, props.currency, locale.value),
)
</script>

<template>
  <div class="flex items-center gap-3">
    <ItemThumb :src="imageUrl" />
    <div class="flex min-w-0 flex-col gap-1">
      <span class="t-h3 text-base break-words">{{ name }}</span>
      <span v-if="priceText" class="t-price">{{ priceText }}</span>
    </div>
  </div>
</template>
