<script setup lang="ts">
import { appConfig } from '@/config'
import { storeToRefs } from 'pinia'
import { watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute } from 'vue-router'

import { useLocale } from '@/composables/useLocale'
import { useAuthStore } from '@/stores/auth'
import { usePageStore } from '@/stores/page'

const { t } = useI18n()
const route = useRoute()
const { user } = storeToRefs(useAuthStore())
const { locale, setLocale } = useLocale()
const page = usePageStore()

// The profile's language wins over the browser's once the user is known (CLAUDE.md §7).
watch(
  () => user.value?.locale,
  (profileLocale) => {
    if (profileLocale && profileLocale !== locale.value) {
      setLocale(profileLocale)
    }
  },
  { immediate: true },
)

// Page title: "<page> · Wishka", translated; a data-driven title (e.g. the item's name) wins.
watch(
  [() => route.meta.titleKey, () => page.title, locale],
  ([titleKey, dynamicTitle]) => {
    const pageTitle = dynamicTitle ?? (titleKey ? t(titleKey) : null)
    document.title = pageTitle ? `${pageTitle} · ${appConfig.appName}` : appConfig.appName
  },
  { immediate: true },
)
</script>

<template>
  <RouterView />
</template>
