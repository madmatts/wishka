<script setup lang="ts">
import { storeToRefs } from 'pinia'
import { useI18n } from 'vue-i18n'

import BrandMark from '@/components/earlyaccess/BrandMark.vue'
import LanguageSwitch from '@/components/earlyaccess/LanguageSwitch.vue'
import AppToasts from '@/components/layout/AppToasts.vue'
import { appConfig } from '@/config'
import { useAuthStore } from '@/stores/auth'

/** The page around a public link (design P5 public-list): brand, language, login; no app shell. */
defineProps<{ /** Where login and registration bring the visitor back to. */ here: string }>()

const { t } = useI18n()
const { isAuthenticated } = storeToRefs(useAuthStore())
</script>

<template>
  <div class="flex min-h-dvh flex-col bg-canvas">
    <header
      class="lg:border-border lg:bg-surface flex items-center gap-2 py-2.5 pr-2 pl-4 lg:gap-4 lg:border-b lg:px-20 lg:py-4"
    >
      <span class="flex flex-1 items-center gap-2">
        <BrandMark :size="26" />
        <span class="wordmark text-lg lg:text-xl">{{ appConfig.appName }}</span>
      </span>
      <LanguageSwitch />
      <RouterLink
        v-if="isAuthenticated"
        :to="{ name: 'shared' }"
        class="btn btn-ghost btn-sm min-h-11"
      >
        {{ t('public.goToApp') }}
      </RouterLink>
      <template v-else>
        <RouterLink
          :to="{ name: 'login', query: { redirect: here } }"
          class="btn btn-ghost btn-sm min-h-11"
        >
          {{ t('auth.login.submit') }}
        </RouterLink>
        <RouterLink
          :to="{ name: 'register', query: { redirect: here } }"
          class="btn btn-secondary hidden lg:inline-flex"
        >
          {{ t('auth.login.createAccount') }}
        </RouterLink>
      </template>
    </header>
    <main
      id="main"
      class="flex w-full max-w-300 flex-1 flex-col gap-4 self-center px-4 pt-2 pb-8 lg:gap-6 lg:py-10"
    >
      <slot />
    </main>
    <AppToasts />
  </div>
</template>
