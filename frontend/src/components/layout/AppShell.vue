<script setup lang="ts">
import { appConfig } from '@/config'
import { ChevronLeft, ChevronRight } from '@lucide/vue'
import { storeToRefs } from 'pinia'
import { computed, onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'

import OfflineBanner from '@/components/pwa/OfflineBanner.vue'
import { useApiErrorToast } from '@/composables/useApiErrorToast'
import { useBackgroundRefresh } from '@/composables/useBackgroundRefresh'
import { DESKTOP_QUERY, useMediaQuery } from '@/composables/useMediaQuery'
import { useAuthStore } from '@/stores/auth'
import { useCirclesStore } from '@/stores/circles'
import { useItemsStore } from '@/stores/items'
import { useListsStore } from '@/stores/lists'
import { useNotificationsStore } from '@/stores/notifications'
import { usePageStore } from '@/stores/page'
import { usePushStore } from '@/stores/push'
import { useReservationsStore } from '@/stores/reservations'
import { useSharedListsStore } from '@/stores/sharedLists'
import AccountMenu from './AccountMenu.vue'
import AppBottomNav from './AppBottomNav.vue'
import AppSidebar from './AppSidebar.vue'
import AppToasts from './AppToasts.vue'
import MoreSheet from './MoreSheet.vue'
import NotificationsBell from './NotificationsBell.vue'
import VerifyEmailBanner from './VerifyEmailBanner.vue'

const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const { user } = storeToRefs(auth)
const { title: pageTitle } = storeToRefs(usePageStore())
const items = useItemsStore()
const lists = useListsStore()
const circles = useCirclesStore()
const sharedLists = useSharedListsStore()
const reservations = useReservationsStore()
const notifications = useNotificationsStore()
const push = usePushStore()
const { showError } = useApiErrorToast()
const moreOpen = ref(false)
const isDesktop = useMediaQuery(DESKTOP_QUERY)

const title = computed(
  () => pageTitle.value ?? (route.meta.titleKey ? t(route.meta.titleKey) : appConfig.appName),
)
/** Sub-pages (add item, item detail…) get a back button instead of the bottom navigation. */
const parent = computed(() => {
  const name = route.meta.parent
  if (!name) {
    return null
  }
  const target = router.getRoutes().find((r) => r.name === name)
  return { name, label: target?.meta.titleKey ? t(target.meta.titleKey) : name }
})

useBackgroundRefresh()
onMounted(() => push.init())

async function logout(): Promise<void> {
  moreOpen.value = false
  // First, while we may still tell the server: the next person here must not get this one's notifications.
  await push.disable().catch(() => undefined)
  try {
    await auth.logout()
  } catch (error) {
    showError(error)
  }
  items.clear()
  lists.clear()
  circles.clear()
  sharedLists.clear()
  reservations.clear()
  notifications.clear()
  await router.push({ name: 'login' })
}
</script>

<template>
  <div class="min-h-dvh lg:flex">
    <a
      href="#main"
      class="sr-only focus:not-sr-only focus:fixed focus:top-2 focus:left-2 focus:z-50"
    >
      {{ t('nav.skipToContent') }}
    </a>
    <AppSidebar class="hidden lg:flex" />
    <div class="flex min-h-dvh min-w-0 flex-1 flex-col">
      <header v-if="parent" class="topbar sticky top-0 z-20 pl-1 lg:hidden">
        <RouterLink
          :to="{ name: parent.name }"
          class="btn btn-ghost btn-icon"
          :aria-label="t('nav.back')"
        >
          <ChevronLeft class="icon" aria-hidden="true" />
        </RouterLink>
        <h1 class="topbar-title truncate">{{ title }}</h1>
        <div v-if="!isDesktop" id="page-actions" class="flex items-center"></div>
      </header>
      <header v-else class="topbar sticky top-0 z-20 lg:hidden">
        <h1 class="topbar-title truncate">{{ title }}</h1>
        <NotificationsBell />
        <AccountMenu v-if="user" :user="user" @logout="logout" />
      </header>
      <main
        id="main"
        class="flex flex-1 flex-col gap-4 px-4 pt-2 lg:gap-6 lg:px-10 lg:py-8"
        :class="parent ? 'pb-0 lg:pb-8' : 'pb-32'"
        tabindex="-1"
      >
        <div v-if="parent" class="hidden items-center justify-between gap-4 lg:flex">
          <nav :aria-label="t('nav.breadcrumb')" class="t-caption flex items-center gap-1">
            <RouterLink :to="{ name: parent.name }">{{ parent.label }}</RouterLink>
            <ChevronRight class="icon icon-sm" aria-hidden="true" />
            <span aria-current="page" class="max-w-md truncate">{{ title }}</span>
          </nav>
          <div class="topbar-desk">
            <NotificationsBell />
            <AccountMenu v-if="user" :user="user" @logout="logout" />
          </div>
        </div>
        <div class="hidden items-start justify-between gap-4 lg:flex">
          <h1 class="t-h1 min-w-0 break-words">{{ title }}</h1>
          <div class="flex items-center gap-2">
            <div v-if="isDesktop" id="page-actions" class="flex items-center gap-2"></div>
            <div v-if="!parent" class="topbar-desk">
              <NotificationsBell />
              <AccountMenu v-if="user" :user="user" @logout="logout" />
            </div>
          </div>
        </div>
        <OfflineBanner />
        <VerifyEmailBanner />
        <RouterView />
      </main>
    </div>
    <AppBottomNav
      v-if="!parent"
      class="lg:hidden"
      :more-open="moreOpen"
      @open-more="moreOpen = true"
    />
    <MoreSheet v-if="moreOpen" @close="moreOpen = false" @logout="logout" />
    <AppToasts :above-bottom-nav="!parent" />
  </div>
</template>
