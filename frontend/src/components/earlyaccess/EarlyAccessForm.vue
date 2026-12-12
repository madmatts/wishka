<script setup lang="ts">
import { CircleAlert, RefreshCw, ShieldCheck } from '@lucide/vue'
import { computed, shallowRef, useTemplateRef } from 'vue'
import { useI18n } from 'vue-i18n'

import { ApiError, NETWORK_ERROR, UNKNOWN_ERROR } from '@/api/problem'
import FormAlert from '@/components/ui/FormAlert.vue'
import TextField from '@/components/ui/TextField.vue'
import { useEarlyAccessSignUp } from '@/composables/useEarlyAccessSignUp'
import { useFormErrors } from '@/composables/useFormErrors'
import TurnstileWidget from './TurnstileWidget.vue'

const props = defineProps<{ siteKey: string | null }>()
const emit = defineEmits<{ signedUp: [email: string] }>()

/** Errors on our side or on the way: the design shows a banner with "try again" and keeps the address. */
const SERVER_ERRORS = new Set(['INTERNAL', NETWORK_ERROR, UNKNOWN_ERROR])
// Just enough to catch "krystyna.nowak@" (design P3b error state); the backend validates properly.
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

const { t } = useI18n()
const { submitting, signUp } = useEarlyAccessSignUp()
const { fieldErrors, formError, setField, reset, applyApiError } = useFormErrors([
  'email',
  'consent',
] as const)

const email = shallowRef('')
const consent = shallowRef(false)
const turnstileToken = shallowRef('')
const serverError = shallowRef(false)
const turnstile = useTemplateRef<InstanceType<typeof TurnstileWidget>>('turnstile')

const emailError = computed(() =>
  fieldErrors.value.email ? t(fieldErrors.value.email) : undefined,
)
const formErrorText = computed(() => (formError.value ? t(`errors.${formError.value}`) : ''))

function validate(): boolean {
  reset()
  serverError.value = false
  if (!EMAIL_PATTERN.test(email.value.trim())) {
    setField('email', 'earlyAccess.form.emailInvalid')
  }
  if (!consent.value) {
    setField('consent', 'earlyAccess.form.consentRequired')
  }
  if (props.siteKey && !turnstileToken.value && !fieldErrors.value.email && consent.value) {
    formError.value = 'CAPTCHA_FAILED'
  }
  return !fieldErrors.value.email && !fieldErrors.value.consent && !formError.value
}

async function submit(): Promise<void> {
  if (submitting.value || !validate()) {
    return
  }
  try {
    await signUp(email.value, turnstileToken.value)
    emit('signedUp', email.value.trim())
  } catch (error) {
    const code = error instanceof ApiError ? error.code : UNKNOWN_ERROR
    if (SERVER_ERRORS.has(code)) {
      serverError.value = true
    } else {
      applyApiError(error, {
        'email.Email': 'earlyAccess.form.emailInvalid',
        'consent.AssertTrue': 'earlyAccess.form.consentRequired',
      })
    }
  } finally {
    turnstile.value?.reset()
  }
}
</script>

<template>
  <div v-if="serverError" class="banner banner-danger" role="alert" data-testid="server-error">
    <CircleAlert class="icon" aria-hidden="true" />
    <div class="flex-1">
      <strong>{{ t('earlyAccess.serverError.title') }}</strong>
      <p>{{ t('earlyAccess.serverError.text') }}</p>
      <div class="actions">
        <button type="button" class="btn btn-secondary" :disabled="submitting" @click="submit">
          <RefreshCw class="icon icon-sm" aria-hidden="true" />{{
            t('earlyAccess.serverError.retry')
          }}
        </button>
      </div>
    </div>
  </div>

  <form
    class="card flex flex-col gap-4 p-5"
    novalidate
    :aria-label="t('earlyAccess.badge')"
    @submit.prevent="submit"
  >
    <FormAlert v-if="formError" :title="formErrorText" data-testid="form-error" />
    <TextField
      id="early-access-email"
      v-model="email"
      type="email"
      autocomplete="email"
      :label="t('earlyAccess.form.email')"
      :error="emailError"
      :maxlength="254"
      required
    />
    <div class="flex flex-col">
      <label class="check py-1">
        <input
          v-model="consent"
          type="checkbox"
          data-testid="early-access-consent"
          :aria-invalid="fieldErrors.consent ? 'true' : undefined"
          :aria-describedby="fieldErrors.consent ? 'early-access-consent-error' : undefined"
        />
        <i18n-t
          keypath="earlyAccess.form.consent"
          tag="span"
          class="t-caption text-text"
          scope="global"
        >
          <template #policy>
            <RouterLink :to="{ name: 'privacy' }">{{
              t('earlyAccess.form.policyLink')
            }}</RouterLink>
          </template>
        </i18n-t>
      </label>
      <span v-if="fieldErrors.consent" id="early-access-consent-error" class="error-text ms-[calc(1.375rem+--spacing(3))]">
        {{ t(fieldErrors.consent) }}
      </span>
    </div>
    <TurnstileWidget ref="turnstile" v-model="turnstileToken" :site-key="siteKey" />
    <button
      type="submit"
      class="btn btn-primary btn-lg btn-block"
      :class="{ 'is-loading': submitting }"
      :aria-busy="submitting"
      :disabled="submitting"
      data-testid="early-access-submit"
    >
      <span v-if="submitting" class="spinner" aria-hidden="true"></span>
      {{ submitting ? t('earlyAccess.form.submitting') : t('earlyAccess.form.submit') }}
    </button>
    <div class="t-caption flex justify-between gap-2 text-xs">
      <span>{{ t('earlyAccess.form.noSpam') }}</span>
      <span class="flex items-center gap-1">
        <ShieldCheck class="icon icon-sm" aria-hidden="true" />{{ t('earlyAccess.form.protected') }}
      </span>
    </div>
  </form>
</template>
