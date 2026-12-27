import { ref } from 'vue'

import { ApiError } from '@/api/problem'
import { usePushStore } from '@/stores/push'
import { useToastStore } from '@/stores/toast'
import { useApiErrorToast } from './useApiErrorToast'

/** Turning push on and off from a button, with the messages around it. */
export function usePushToggle() {
  const push = usePushStore()
  const toast = useToastStore()
  const { showError } = useApiErrorToast()
  const busy = ref(false)

  async function run(action: () => Promise<void>): Promise<void> {
    busy.value = true
    try {
      await action()
    } catch (error) {
      if (error instanceof ApiError) {
        showError(error)
      } else {
        // The browser's push service refused or can't be reached.
        toast.show('error', 'pwa.push.failed')
      }
    } finally {
      busy.value = false
    }
  }

  const enable = () =>
    run(async () => {
      if ((await push.enable()) === 'on') {
        toast.show('success', 'pwa.push.enabled')
      }
    })

  const disable = () =>
    run(async () => {
      await push.disable()
      toast.show('info', 'pwa.push.disabled')
    })

  return { busy, enable, disable }
}
