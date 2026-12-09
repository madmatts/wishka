<script setup lang="ts">
import { onBeforeUnmount, onMounted, useTemplateRef } from 'vue'

import { useLocale } from '@/composables/useLocale'
import { loadTurnstile, type TurnstileApi } from '@/composables/useTurnstileScript'

const props = defineProps<{
  /** Cloudflare site key; without one (local dev) nothing is rendered and the token stays empty. */
  siteKey: string | null
}>()

/** The current Turnstile token; empty until the check passes and again after it expires. */
const token = defineModel<string>({ required: true })

const container = useTemplateRef<HTMLDivElement>('container')
const { locale } = useLocale()
let api: TurnstileApi | null = null
let widgetId: string | null = null

onMounted(async () => {
  if (!props.siteKey || !container.value) {
    return
  }
  try {
    api = await loadTurnstile()
  } catch {
    return // The backend rejects the sign-up with CAPTCHA_FAILED, which the form explains.
  }
  widgetId = api.render(container.value, {
    sitekey: props.siteKey,
    language: locale.value,
    callback: (value) => (token.value = value),
    'expired-callback': () => (token.value = ''),
    'error-callback': () => (token.value = ''),
  })
})

onBeforeUnmount(() => {
  if (api && widgetId) {
    api.remove(widgetId)
  }
})

/** A token works once: after each submit the form asks for a fresh one. */
function reset(): void {
  token.value = ''
  if (api && widgetId) {
    api.reset(widgetId)
  }
}

defineExpose({ reset })
</script>

<template>
  <div v-if="siteKey" ref="container" class="min-h-[65px]" data-testid="turnstile"></div>
</template>
