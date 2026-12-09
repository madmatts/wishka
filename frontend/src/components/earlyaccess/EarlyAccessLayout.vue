<script setup lang="ts">
import { useI18n } from 'vue-i18n'

import AppToasts from '@/components/layout/AppToasts.vue'
import { useEarlyAccessConfig } from '@/composables/useEarlyAccessConfig'
import { appConfig } from '@/config'
import BrandMark from './BrandMark.vue'
import LanguageSwitch from './LanguageSwitch.vue'

const { t } = useI18n()
const { config } = useEarlyAccessConfig()
const SEPARATOR = '·'
</script>

<template>
  <!-- Public pre-launch pages (design P3b): no app shell, own header and footer. -->
  <div class="flex min-h-dvh flex-col bg-canvas lg:bg-accent-50">
    <header class="flex items-center justify-between py-3 pr-3 pl-5 lg:px-20 lg:py-5">
      <span class="flex items-center gap-2">
        <BrandMark :size="30" />
        <span class="wordmark text-xl lg:text-2xl">{{ appConfig.appName }}</span>
      </span>
      <LanguageSwitch />
    </header>
    <main
      id="main"
      class="flex flex-1 flex-col gap-5 px-5 pt-3 pb-7 lg:grid lg:grid-cols-[minmax(0,560px)_minmax(0,420px)] lg:items-center lg:justify-center lg:gap-24 lg:px-20 lg:pb-16"
    >
      <div class="flex flex-col gap-5 lg:gap-6">
        <slot />
      </div>
      <div class="hidden lg:block">
        <slot name="aside" />
      </div>
    </main>
    <footer class="t-caption border-t border-accent-200 px-5 py-4 lg:px-20">
      {{ appConfig.appName }} <span aria-hidden="true">{{ SEPARATOR }}</span>
      <RouterLink :to="{ name: 'privacy' }">{{ t('earlyAccess.footer.privacy') }}</RouterLink>
      <template v-if="config?.contactEmail">
        <span aria-hidden="true">{{ SEPARATOR }}</span>
        <a :href="`mailto:${config.contactEmail}`">{{ config.contactEmail }}</a>
      </template>
    </footer>
    <AppToasts />
  </div>
</template>
