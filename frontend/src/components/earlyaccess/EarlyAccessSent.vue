<script setup lang="ts">
import { Mail } from '@lucide/vue'
import { shallowRef, useTemplateRef } from 'vue'
import { useI18n } from 'vue-i18n'

import { useApiErrorToast } from '@/composables/useApiErrorToast'
import { useEarlyAccessSignUp } from '@/composables/useEarlyAccessSignUp'
import { useToastStore } from '@/stores/toast'
import TurnstileWidget from './TurnstileWidget.vue'

const props = defineProps<{ email: string; siteKey: string | null }>()

const { t } = useI18n()
const toast = useToastStore()
const { showError } = useApiErrorToast()
const { submitting, signUp } = useEarlyAccessSignUp()
const turnstileToken = shallowRef('')
const turnstile = useTemplateRef<InstanceType<typeof TurnstileWidget>>('turnstile')

/** "Send again" is a repeated sign-up: a pending address gets a new link, a confirmed one nothing. */
async function resend(): Promise<void> {
  try {
    await signUp(props.email, turnstileToken.value)
    toast.show('info', 'earlyAccess.sent.resent', { email: props.email })
  } catch (error) {
    showError(error)
  } finally {
    turnstile.value?.reset()
  }
}
</script>

<template>
  <section
    class="flex flex-col items-center gap-4 text-center lg:card lg:items-start lg:p-8 lg:text-left"
  >
    <span class="result-art bg-info-50 text-info-700"
      ><Mail class="icon" aria-hidden="true"
    /></span>
    <h1 class="t-h1" role="status">{{ t('earlyAccess.sent.title') }}</h1>
    <i18n-t
      keypath="earlyAccess.sent.text"
      tag="p"
      class="t-body-lg text-text-muted"
      scope="global"
    >
      <template #email>
        <strong class="text-text">{{ email }}</strong>
      </template>
    </i18n-t>
    <p class="t-caption">{{ t('earlyAccess.sent.note') }}</p>
    <TurnstileWidget ref="turnstile" v-model="turnstileToken" :site-key="siteKey" />
    <button
      type="button"
      class="btn btn-ghost btn-block lg:w-auto"
      :disabled="submitting || (siteKey !== null && !turnstileToken)"
      data-testid="early-access-resend"
      @click="resend"
    >
      {{ t('earlyAccess.sent.resend') }}
    </button>
  </section>
</template>
