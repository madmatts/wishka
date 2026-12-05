<script setup lang="ts">
import { Gift } from '@lucide/vue'
import { useI18n } from 'vue-i18n'

import { DESKTOP_QUERY, useMediaQuery } from '@/composables/useMediaQuery'

const { t } = useI18n()
/** Design: display size on desktop, h1 size on mobile. */
const isDesktop = useMediaQuery(DESKTOP_QUERY)
</script>

<template>
  <div class="flex flex-col gap-3">
    <span class="badge badge-accent self-start">
      <Gift class="icon" aria-hidden="true" />{{ t('earlyAccess.badge') }}
    </span>
    <h1 :class="isDesktop ? 't-display' : 't-h1'">{{ t('earlyAccess.title') }}</h1>
    <p class="t-body-lg text-text-muted">{{ t('earlyAccess.lead') }}</p>
  </div>
</template>
