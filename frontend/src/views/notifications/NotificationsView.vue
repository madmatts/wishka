<script setup lang="ts">
import { Settings } from '@lucide/vue'
import { storeToRefs } from 'pinia'
import { useTemplateRef } from 'vue'
import { useI18n } from 'vue-i18n'

import NotificationFeed from '@/components/notifications/NotificationFeed.vue'
import { DESKTOP_QUERY, useMediaQuery } from '@/composables/useMediaQuery'
import { useNotificationsStore } from '@/stores/notifications'

/** Notification center (design P7 notifs). */
const { t } = useI18n()
const { unread } = storeToRefs(useNotificationsStore())
const isDesktop = useMediaQuery(DESKTOP_QUERY)
const feed = useTemplateRef<InstanceType<typeof NotificationFeed>>('feed')
</script>

<template>
  <div class="-mx-2 flex flex-1 flex-col gap-3 pb-8 lg:mx-0 lg:w-full lg:max-w-160">
    <Teleport defer to="#page-actions">
      <button
        v-if="unread > 0"
        type="button"
        class="btn btn-ghost"
        data-testid="mark-all"
        @click="feed?.markAllRead()"
      >
        {{ t('notifications.markAll') }}
      </button>
      <RouterLink
        v-if="isDesktop"
        :to="{ name: 'notification-preferences' }"
        class="btn btn-ghost btn-icon"
        :aria-label="t('notifications.settings')"
      >
        <Settings class="icon" aria-hidden="true" />
      </RouterLink>
    </Teleport>
    <NotificationFeed ref="feed" heading-level="h2" id-prefix="page" />
    <!-- On mobile the top bar has no room for it next to "mark all". -->
    <RouterLink
      v-if="!isDesktop"
      :to="{ name: 'notification-preferences' }"
      class="btn btn-ghost self-center"
    >
      <Settings class="icon" aria-hidden="true" />{{ t('notifications.settings') }}
    </RouterLink>
  </div>
</template>
