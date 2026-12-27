<script setup lang="ts">
import { BellRing, RefreshCw, TriangleAlert } from '@lucide/vue'
import { computed, onMounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'

import { notificationsApi } from '@/api/notifications'
import { useApiErrorToast } from '@/composables/useApiErrorToast'
import { useNotificationsStore } from '@/stores/notifications'
import type { InAppNotification } from '@/types/notifications'
import NotificationRow from './NotificationRow.vue'

/** The list itself (design P7 notifs): grouped by day, used by the page and by the desktop dropdown. */
const props = defineProps<{ headingLevel: 'h2' | 'h3'; idPrefix: string }>()
const emit = defineEmits<{ open: [] }>()

const { t } = useI18n()
const store = useNotificationsStore()
const { showError } = useApiErrorToast()

const notifications = ref<InAppNotification[] | null>(null)
const nextBefore = ref<number | null>(null)
const failed = ref(false)
const loadingMore = ref(false)

const DAYS = ['today', 'yesterday', 'earlier'] as const
type Day = (typeof DAYS)[number]

const groups = computed(() =>
  DAYS.map((day) => ({
    day,
    rows: (notifications.value ?? []).filter(({ createdAt }) => dayOf(createdAt) === day),
  })).filter(({ rows }) => rows.length > 0),
)

function dayOf(createdAt: string): Day {
  const midnight = new Date()
  midnight.setHours(0, 0, 0, 0)
  const created = new Date(createdAt)
  if (created >= midnight) {
    return 'today'
  }
  midnight.setDate(midnight.getDate() - 1)
  return created >= midnight ? 'yesterday' : 'earlier'
}

async function load(): Promise<void> {
  failed.value = false
  try {
    const page = await notificationsApi.list()
    notifications.value = page.notifications
    nextBefore.value = page.nextBefore
    store.setUnread(page.unreadCount)
  } catch {
    // A background reload that fails keeps what is already shown.
    failed.value = notifications.value === null
  }
}
onMounted(load)
watch(() => store.arrivals, load)

async function loadMore(): Promise<void> {
  if (nextBefore.value === null) {
    return
  }
  loadingMore.value = true
  try {
    const page = await notificationsApi.list(nextBefore.value)
    notifications.value = [...(notifications.value ?? []), ...page.notifications]
    nextBefore.value = page.nextBefore
  } catch (error) {
    showError(error)
  } finally {
    loadingMore.value = false
  }
}

function open(notification: InAppNotification): void {
  if (!notification.read) {
    notification.read = true
    store.setUnread(store.unread - 1)
    // Not worth an error message: at worst it stays marked as unread.
    notificationsApi.markRead(notification.id).catch(() => undefined)
  }
  emit('open')
}

async function markAllRead(): Promise<void> {
  try {
    await notificationsApi.markAllRead()
    notifications.value?.forEach((notification) => (notification.read = true))
    store.setUnread(0)
  } catch (error) {
    showError(error)
  }
}
defineExpose({ markAllRead })
</script>

<template>
  <div v-if="failed" class="banner banner-danger" role="alert">
    <TriangleAlert class="icon" aria-hidden="true" />
    <div class="flex-1">
      <strong>{{ t('notifications.errorTitle') }}</strong>
      <div class="actions">
        <button type="button" class="btn btn-secondary" @click="load">
          <RefreshCw class="icon" aria-hidden="true" />{{ t('common.retry') }}
        </button>
      </div>
    </div>
  </div>

  <div v-else-if="notifications === null" class="flex flex-col gap-1" aria-busy="true">
    <span class="sr-only" role="status">{{ t('common.loading') }}</span>
    <div v-for="n in 4" :key="n" class="flex gap-3 p-3">
      <div class="skeleton size-10 shrink-0 rounded-md"></div>
      <div class="flex flex-1 flex-col gap-2">
        <div class="skeleton h-4 w-[90%]"></div>
        <div class="skeleton h-3 w-[25%]"></div>
      </div>
    </div>
  </div>

  <div
    v-else-if="notifications.length === 0"
    class="empty my-auto"
    data-testid="notifications-empty"
  >
    <div class="empty-art bg-success-50 text-success-700" aria-hidden="true">
      <BellRing class="icon icon-xl" />
    </div>
    <component :is="headingLevel" class="t-h2">{{ t('notifications.empty.title') }}</component>
    <p class="t-body text-text-muted max-w-80">{{ t('notifications.empty.text') }}</p>
  </div>

  <div v-else class="flex flex-col gap-3">
    <section
      v-for="group in groups"
      :key="group.day"
      class="flex flex-col gap-1"
      :aria-labelledby="`${props.idPrefix}-${group.day}`"
    >
      <component
        :is="headingLevel"
        :id="`${props.idPrefix}-${group.day}`"
        class="t-overline px-3 py-1"
      >
        {{ t(`notifications.day.${group.day}`) }}
      </component>
      <ul class="m-0 flex list-none flex-col gap-1 p-0">
        <li v-for="notification in group.rows" :key="notification.id">
          <NotificationRow
            :notification="notification"
            :recent="group.day !== 'earlier'"
            @open="open(notification)"
          />
        </li>
      </ul>
    </section>
    <button
      v-if="nextBefore !== null"
      type="button"
      class="btn btn-ghost self-center"
      :disabled="loadingMore"
      @click="loadMore"
    >
      {{ t('notifications.older') }}
    </button>
  </div>
</template>
