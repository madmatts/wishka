import { onBeforeUnmount, onMounted } from 'vue'
import { useRouter } from 'vue-router'

import type { WorkerMessage } from '@/pwa/messages'
import { useNotificationsStore } from '@/stores/notifications'

const INTERVAL_MS = 60_000

/** Keeps the bell up to date: every minute while visible, on coming back to the tab, and when a push arrives. */
export function useBackgroundRefresh(): void {
  const store = useNotificationsStore()
  const router = useRouter()
  let timer: ReturnType<typeof setInterval> | undefined

  function refreshIfVisible(): void {
    if (document.visibilityState === 'visible') {
      void store.refresh()
    }
  }

  function onWorkerMessage({ data }: MessageEvent<WorkerMessage>): void {
    if (data.type === 'notification-arrived') {
      void store.refresh()
    } else if (data.type === 'open') {
      void router.push(data.path)
    }
  }

  onMounted(() => {
    refreshIfVisible()
    timer = setInterval(refreshIfVisible, INTERVAL_MS)
    document.addEventListener('visibilitychange', refreshIfVisible)
    navigator.serviceWorker?.addEventListener('message', onWorkerMessage)
  })
  onBeforeUnmount(() => {
    clearInterval(timer)
    document.removeEventListener('visibilitychange', refreshIfVisible)
    navigator.serviceWorker?.removeEventListener('message', onWorkerMessage)
  })
}
