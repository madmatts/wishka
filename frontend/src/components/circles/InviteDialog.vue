<script setup lang="ts">
import { CircleAlert, Info, X } from '@lucide/vue'
import { computed, ref } from 'vue'
import { useI18n } from 'vue-i18n'

import BaseDialog from '@/components/ui/BaseDialog.vue'
import { isEmail, MAX_INVITE_EMAILS, splitEmails } from './inviteEmails'

/**
 * Invite people to a circle (design P4 invite): one or more addresses as chips, separated by comma or Enter. An
 * incomplete address is shown as an error chip and blocks sending until it's fixed or removed.
 */
const props = defineProps<{ circleName: string; busy?: boolean }>()
const emit = defineEmits<{ close: []; submit: [emails: string[]] }>()

const { t } = useI18n()
const emails = ref<string[]>([])
const draft = ref('')
const serverError = ref<string | null>(null)

const invalid = computed(() => emails.value.filter((email) => !isEmail(email)))
const tooMany = computed(() => emails.value.length > MAX_INVITE_EMAILS)
const error = computed(() => {
  if (serverError.value) {
    return serverError.value
  }
  if (invalid.value.length > 0) {
    return t('circles.invite.invalid', { email: invalid.value[0] })
  }
  return tooMany.value ? t('circles.invite.tooMany', { max: MAX_INVITE_EMAILS }) : null
})
const canSend = computed(
  () => emails.value.length > 0 && invalid.value.length === 0 && !tooMany.value && !props.busy,
)

function commit(): void {
  const parts = splitEmails(draft.value)
  draft.value = ''
  serverError.value = null
  for (const part of parts) {
    if (!emails.value.some((email) => email.toLowerCase() === part.toLowerCase())) {
      emails.value.push(part)
    }
  }
}

function onKeydown(event: KeyboardEvent): void {
  if (event.key === 'Enter' || event.key === ',' || event.key === ';') {
    event.preventDefault()
    commit()
  } else if (event.key === 'Backspace' && draft.value === '' && emails.value.length > 0) {
    emails.value.pop()
  }
}

function onPaste(event: ClipboardEvent): void {
  const text = event.clipboardData?.getData('text') ?? ''
  if (/[\s,;]/.test(text.trim())) {
    event.preventDefault()
    draft.value += text
    commit()
  }
}

function remove(index: number): void {
  emails.value.splice(index, 1)
  serverError.value = null
}

function submit(): void {
  commit()
  if (canSend.value) {
    emit('submit', [...emails.value])
  }
}

/** The parent shows a refused address (already a member, the owner's own) on the field. */
defineExpose({ setError: (message: string) => (serverError.value = message) })
</script>

<template>
  <BaseDialog :title="t('circles.invite.title', { name: circleName })" @close="emit('close')">
    <form class="flex flex-col gap-4" novalidate @submit.prevent="submit">
      <div class="field">
        <label class="label" for="invite-emails">{{ t('circles.invite.label') }}</label>
        <div
          class="input flex min-h-14 flex-wrap items-center gap-2 p-2"
          :aria-invalid="error ? 'true' : undefined"
        >
          <span
            v-for="(email, index) in emails"
            :key="email"
            class="badge py-1.5 pr-1.5 pl-3 text-sm"
            :class="isEmail(email) ? 'badge-neutral' : 'badge-danger'"
            data-testid="invite-chip"
          >
            {{ email }}
            <button
              type="button"
              class="btn btn-ghost btn-icon size-7 min-h-7"
              :aria-label="t('circles.invite.removeEmail', { email })"
              @click="remove(index)"
            >
              <X class="icon icon-sm" aria-hidden="true" />
            </button>
          </span>
          <input
            id="invite-emails"
            v-model="draft"
            type="email"
            inputmode="email"
            autocomplete="off"
            class="min-w-30 flex-1 border-0 bg-transparent outline-none"
            :placeholder="
              emails.length ? t('circles.invite.placeholderMore') : t('circles.invite.placeholder')
            "
            aria-describedby="invite-emails-hint"
            :aria-errormessage="error ? 'invite-emails-error' : undefined"
            @keydown="onKeydown"
            @paste="onPaste"
            @blur="commit"
          />
        </div>
        <span v-if="error" id="invite-emails-error" class="error-text" role="alert">
          <CircleAlert class="icon icon-sm" aria-hidden="true" />{{ error }}
        </span>
        <span id="invite-emails-hint" class="hint">{{ t('circles.invite.hint') }}</span>
      </div>

      <div class="banner banner-info">
        <Info class="icon" aria-hidden="true" />
        <div>
          <strong>{{ t('circles.invite.whatTitle') }}</strong>
          <p>{{ t('circles.invite.whatText', { name: circleName }) }}</p>
        </div>
      </div>

      <div class="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
        <button type="button" class="btn btn-ghost hidden lg:inline-flex" @click="emit('close')">
          {{ t('common.cancel') }}
        </button>
        <button type="submit" class="btn btn-primary btn-lg btn-block lg:w-auto" :disabled="busy">
          {{
            invalid.length === 0 && emails.length > 0
              ? t('circles.invite.send', { count: emails.length }, emails.length)
              : t('circles.invite.sendPlain')
          }}
        </button>
      </div>
    </form>
  </BaseDialog>
</template>
