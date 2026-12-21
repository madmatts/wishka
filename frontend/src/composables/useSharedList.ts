import { ref, watch } from 'vue'

import { ApiError } from '@/api/problem'
import { sharedListsApi } from '@/api/sharing'
import type { GiverList } from '@/types/giver'

/** Loads one list shared with me. `unavailable`: never shared, no longer shared, or deleted (the API doesn't say). */
export function useSharedList(id: () => number) {
  const list = ref<GiverList | null>(null)
  const unavailable = ref(false)
  const failed = ref(false)

  async function load(): Promise<void> {
    unavailable.value = false
    failed.value = false
    try {
      list.value = await sharedListsApi.get(id())
    } catch (error) {
      list.value = null
      if (error instanceof ApiError && error.status === 404) {
        unavailable.value = true
      } else {
        failed.value = true
      }
    }
  }
  watch(id, load, { immediate: true })

  return { list, unavailable, failed, load }
}
