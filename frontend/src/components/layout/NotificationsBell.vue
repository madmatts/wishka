<script setup lang="ts">
import { Bell } from '@lucide/vue'
import { storeToRefs } from 'pinia'
import { computed, onBeforeUnmount, onMounted, ref, useTemplateRef } from 'vue'
import { useI18n } from 'vue-i18n'

import NotificationFeed from '@/components/notifications/NotificationFeed.vue'
import { DESKTOP_QUERY, useMediaQuery } from '@/composables/useMediaQuery'
import { useNotificationsStore } from '@/stores/notifications'

/** Mobile: a link to the notifications page. Desktop: a dropdown with the same list (design P7). */
const { t } = useI18n()
const store = useNotificationsStore()
const { unread } = storeToRefs(store)
const isDesktop = useMediaQuery(DESKTOP_QUERY)

const open = ref(false)
const root = useTemplateRef<HTMLElement>('root')
const button = useTemplateRef<HTMLButtonElement>('button')
const feed = useTemplateRef<InstanceType<typeof NotificationFeed>>('feed')

const label = computed(() =>
  unread.value > 0 ? t('nav.notificationsUnread', { count: unread.value }) : t('nav.notifications'),
)
const badge = computed(() => (unread.value > 99 ? '99+' : String(unread.value)))

function close(): void {
  open.value = false
  button.value?.focus()
}

function onDocumentClick(event: MouseEvent): void {
  if (open.value && root.value && !root.value.contains(event.target as Node)) {
    open.value = false
  }
}
onMounted(() => document.addEventListener('click', onDocumentClick))
onBeforeUnmount(() => document.removeEventListener('click', onDocumentClick))
</script>

<template>
  <div v-if="isDesktop" ref="root" class="relative" @keydown.esc="close">
    <button
      ref="button"
      type="button"
      class="btn btn-ghost btn-icon relative"
      :class="{ 'bg-surface-sunken': open }"
      :aria-label="label"
      :aria-expanded="open"
      data-testid="bell"
      @click="open = !open"
    >
      <Bell class="icon" aria-hidden="true" />
      <span v-if="unread > 0" class="nav-dot" aria-hidden="true">{{ badge }}</span>
    </button>
    <section
      v-if="open"
      class="menu absolute right-0 z-40 mt-2 max-h-160 w-105"
      :aria-label="t('nav.notifications')"
      data-testid="notifications-dropdown"
    >
      <header class="flex items-center justify-between gap-2 py-1 pr-1 pl-3">
        <h2 class="t-h3">{{ t('nav.notifications') }}</h2>
        <button
          v-if="unread > 0"
          type="button"
          class="btn btn-ghost btn-sm"
          @click="feed?.markAllRead()"
        >
          {{ t('notifications.markAll') }}
        </button>
      </header>
      <div class="min-h-0 flex-1 overflow-y-auto">
        <NotificationFeed ref="feed" heading-level="h3" id-prefix="bell" @open="open = false" />
      </div>
      <div class="menu-sep"></div>
      <footer class="flex justify-between">
        <RouterLink :to="{ name: 'notifications' }" class="btn btn-ghost" @click="open = false">
          {{ t('notifications.seeAll') }}
        </RouterLink>
        <RouterLink
          :to="{ name: 'notification-preferences' }"
          class="btn btn-ghost"
          @click="open = false"
        >
          {{ t('notifications.settingsShort') }}
        </RouterLink>
      </footer>
    </section>
  </div>
  <RouterLink
    v-else
    :to="{ name: 'notifications' }"
    class="btn btn-ghost btn-icon relative"
    :aria-label="label"
    data-testid="bell"
  >
    <Bell class="icon" aria-hidden="true" />
    <span v-if="unread > 0" class="nav-dot" aria-hidden="true">{{ badge }}</span>
  </RouterLink>
</template>
