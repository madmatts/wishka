<script setup lang="ts">
import { CircleCheck, Info, TriangleAlert } from '@lucide/vue'
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'

import type { PreviewOutcome } from '@/types/api'

/** What reading the shop page gave us (design P2 additem-found / -partial / -blocked). */
const props = defineProps<{ outcome: PreviewOutcome }>()
const { t } = useI18n()

const kind = computed(() =>
  props.outcome === 'FOUND' ? 'success' : props.outcome === 'PARTIAL' ? 'warning' : 'info',
)
const icon = computed(() =>
  kind.value === 'success' ? CircleCheck : kind.value === 'warning' ? TriangleAlert : Info,
)
</script>

<template>
  <div class="banner" :class="`banner-${kind}`" role="status" data-testid="outcome-banner">
    <component :is="icon" class="icon" aria-hidden="true" />
    <div>
      <strong>{{ t(`items.outcome.${outcome}.title`) }}</strong>
      <p>{{ t(`items.outcome.${outcome}.text`) }}</p>
    </div>
  </div>
</template>
