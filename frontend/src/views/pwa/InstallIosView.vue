<script setup lang="ts">
import { Share, SquarePlus } from '@lucide/vue'
import { useI18n } from 'vue-i18n'

import BrandMark from '@/components/earlyaccess/BrandMark.vue'

/** How to put the app on an iPhone's home screen, the only place where push works there (design P7 push-ios). */
const { t } = useI18n()
</script>

<template>
  <div class="flex max-w-160 flex-1 flex-col gap-4 pb-4">
    <div class="flex flex-col gap-2">
      <h2 class="t-h2">{{ t('pwa.ios.title') }}</h2>
      <p class="t-body text-text-muted">{{ t('pwa.ios.text') }}</p>
    </div>
    <ol class="m-0 flex list-none flex-col gap-3 p-0">
      <li v-for="step in 3" :key="step" class="card flex items-center gap-4 p-4">
        <span class="avatar bg-primary text-white" aria-hidden="true">{{ step }}</span>
        <span class="t-label flex-1 text-base">{{ t(`pwa.ios.step${step}`) }}</span>
        <span
          class="bg-surface-sunken text-info-600 grid size-16 shrink-0 place-items-center rounded-md"
          aria-hidden="true"
        >
          <Share v-if="step === 1" class="icon icon-xl" />
          <SquarePlus v-else-if="step === 2" class="icon icon-xl" />
          <BrandMark v-else :size="40" />
        </span>
      </li>
    </ol>
    <p class="t-caption">{{ t('pwa.ios.hint') }}</p>
    <div class="action-bar mt-auto lg:mt-0">
      <RouterLink :to="{ name: 'items' }" class="btn btn-ghost btn-lg btn-block lg:w-auto">
        {{ t('pwa.ios.later') }}
      </RouterLink>
    </div>
  </div>
</template>
