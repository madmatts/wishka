import { defineStore } from 'pinia'
import { ref } from 'vue'

import { notificationsApi } from '@/api/notifications'

/** The number on the bell. */
export const useNotificationsStore = defineStore('notifications', () => {
  const unread = ref(0)
  /** Goes up when something new may have arrived, so an open list can reload. */
  const arrivals = ref(0)

  /** Quiet: a failed background refresh keeps the last number. */
  async function refresh(): Promise<void> {
    try {
      const { count } = await notificationsApi.unreadCount()
      if (count > unread.value) {
        arrivals.value++
      }
      unread.value = count
    } catch {
      // Offline or logged out; the next refresh will tell.
    }
  }

  function setUnread(count: number): void {
    unread.value = Math.max(0, count)
  }

  function clear(): void {
    unread.value = 0
  }

  return { unread, arrivals, refresh, setUnread, clear }
})
