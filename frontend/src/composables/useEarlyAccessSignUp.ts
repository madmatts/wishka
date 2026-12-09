import { shallowRef } from 'vue'

import { earlyAccessApi } from '@/api/earlyAccess'
import { useLocale } from '@/composables/useLocale'

/**
 * Sends a sign-up in the page's current language (the emails follow it). Used by the form and by "send again" on
 * the "check your inbox" page; the backend treats both the same way.
 */
export function useEarlyAccessSignUp() {
  const { locale } = useLocale()
  const submitting = shallowRef(false)

  async function signUp(email: string, turnstileToken: string): Promise<void> {
    submitting.value = true
    try {
      await earlyAccessApi.signUp({
        email: email.trim(),
        consent: true,
        locale: locale.value,
        turnstileToken,
      })
    } finally {
      submitting.value = false
    }
  }

  return { submitting, signUp }
}
