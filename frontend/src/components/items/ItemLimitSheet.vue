<script setup lang="ts">
import { MailCheck } from '@lucide/vue'
import { ref } from 'vue'
import { useI18n } from 'vue-i18n'

import { authApi } from '@/api/auth'
import BaseDialog from '@/components/ui/BaseDialog.vue'
import { useApiErrorToast } from '@/composables/useApiErrorToast'
import { useCooldown } from '@/composables/useCooldown'
import { useToastStore } from '@/stores/toast'

/** "You already have 5 items": the limit before the email address is confirmed (D-6, design P1 limit-items). */
const props = defineProps<{ max: number; email: string }>()
const emit = defineEmits<{ close: [] }>()

const { t } = useI18n()
const toast = useToastStore()
const { showError } = useApiErrorToast()
const cooldown = useCooldown(60)
const sending = ref(false)

async function resend(): Promise<void> {
  sending.value = true
  try {
    await authApi.resendVerification()
    toast.show('info', 'auth.verify.resent', { email: props.email })
    cooldown.start()
  } catch (error) {
    showError(error)
  } finally {
    sending.value = false
  }
}
</script>

<template>
  <BaseDialog :title="t('items.limit.title', { max })" @close="emit('close')">
    <div class="result-art bg-accent-100 text-accent-800 size-18 self-center" aria-hidden="true">
      <MailCheck class="icon icon-xl" />
    </div>
    <p class="t-body text-text-muted text-center">{{ t('items.limit.text') }}</p>
    <i18n-t keypath="items.limit.waiting" tag="p" class="t-body text-center" scope="global">
      <template #email>
        <strong>{{ email }}</strong>
      </template>
    </i18n-t>
    <div class="flex flex-col gap-2">
      <button
        type="button"
        class="btn btn-primary btn-lg btn-block"
        :disabled="sending || cooldown.active.value"
        @click="resend"
      >
        {{
          cooldown.active.value
            ? t('auth.verify.resendIn', { time: cooldown.label.value })
            : t('items.limit.resend')
        }}
      </button>
      <button type="button" class="btn btn-ghost btn-block" @click="emit('close')">
        {{ t('items.limit.ok') }}
      </button>
    </div>
  </BaseDialog>
</template>
