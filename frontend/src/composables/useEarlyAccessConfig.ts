import { readonly, shallowRef } from 'vue'

import { earlyAccessApi } from '@/api/earlyAccess'
import type { EarlyAccessConfig } from '@/types/api'

const FALLBACK: EarlyAccessConfig = { enabled: false, turnstileSiteKey: null, contactEmail: '' }

const config = shallowRef<EarlyAccessConfig | null>(null)
let loading: Promise<EarlyAccessConfig> | null = null

/**
 * Loads the early-access settings once per page load. If the backend can't be reached the page counts as off, so
 * visitors fall back to the normal login page.
 */
export function loadEarlyAccessConfig(): Promise<EarlyAccessConfig> {
  if (config.value) {
    return Promise.resolve(config.value)
  }
  loading ??= earlyAccessApi
    .config()
    .catch(() => FALLBACK)
    .then((value) => {
      config.value = value
      return value
    })
    .finally(() => {
      loading = null
    })
  return loading
}

export function useEarlyAccessConfig() {
  void loadEarlyAccessConfig()
  return { config: readonly(config) }
}
