<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'

import type { InAppNotification } from '@/types/notifications'
import { ACTORS, present, TONES } from './present'

const props = defineProps<{
  notification: InAppNotification
  /** Time for today and yesterday, a date for older ones. */
  recent: boolean
}>()
const emit = defineEmits<{ open: [] }>()

const { t, d } = useI18n()
const view = computed(() => present(props.notification))
const when = computed(() =>
  d(new Date(props.notification.createdAt), props.recent ? 'time' : 'short'),
)
</script>

<template>
  <RouterLink
    :to="notification.path"
    class="text-text flex items-start gap-3 rounded-md p-3 no-underline"
    :class="notification.read ? 'hover:bg-surface-sunken' : 'bg-primary-50'"
    data-testid="notification"
    @click="emit('open')"
  >
    <span class="thumb size-10" :class="TONES[view.tone]" aria-hidden="true">
      <component :is="view.icon" class="icon" />
    </span>
    <span class="flex min-w-0 flex-1 flex-col gap-1">
      <span
        class="t-body break-words"
        :class="notification.read ? 'text-text-muted' : 'font-medium'"
      >
        <span v-if="!notification.read" class="sr-only">{{ t('notifications.unread') }}</span>
        <i18n-t :keypath="view.key" :plural="view.count" tag="span" scope="global">
          <template v-for="(value, name) in view.params" :key="name" #[name]>
            <strong v-if="ACTORS.includes(String(name))">{{ value }}</strong>
            <template v-else>{{ value }}</template>
          </template>
        </i18n-t>
      </span>
      <template v-if="notification.type === 'RESERVATION_CONFLICT_REQUEST'">
        <span v-if="notification.params.message" class="t-caption break-words whitespace-pre-line">
          {{ t('notifications.askMessage', { message: notification.params.message }) }}
        </span>
        <span v-if="notification.params.askerEmail" class="t-caption break-words">
          {{ t('notifications.replyTo', { email: notification.params.askerEmail }) }}
        </span>
      </template>
      <time class="t-caption text-xs" :datetime="notification.createdAt">{{ when }}</time>
    </span>
    <span
      v-if="!notification.read"
      class="bg-primary mt-1.5 size-2.5 shrink-0 rounded-full"
      aria-hidden="true"
    ></span>
  </RouterLink>
</template>
