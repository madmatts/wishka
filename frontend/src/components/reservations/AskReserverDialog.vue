<script setup lang="ts">
import { CircleCheck, TriangleAlert } from '@lucide/vue'
import { ref } from 'vue'
import { useI18n } from 'vue-i18n'

import BaseDialog from '@/components/ui/BaseDialog.vue'
import type { GiftDetails } from '@/types/giver'
import GiftSummary from './GiftSummary.vue'

/** "Ask the reserver" (design P6 ask-modal): says clearly that my name and email are shared (D-7). */
const MAX_LENGTH = 300

defineProps<{ item: GiftDetails; busy: boolean; sent: boolean }>()
const emit = defineEmits<{ close: []; send: [message: string] }>()

const { t } = useI18n()
const message = ref('')
</script>

<template>
  <BaseDialog v-if="sent" :title="t('reservations.ask.sentTitle')" @close="emit('close')">
    <div class="flex flex-col items-center gap-4 text-center" role="status">
      <div class="result-art bg-success-50 text-success-700" aria-hidden="true">
        <CircleCheck class="icon" />
      </div>
      <p class="t-body-lg text-text-muted max-w-80">{{ t('reservations.ask.sentText') }}</p>
      <button type="button" class="btn btn-primary btn-lg btn-block" @click="emit('close')">
        {{ t('reservations.ask.done') }}
      </button>
    </div>
  </BaseDialog>
  <BaseDialog v-else :title="t('reservations.ask.title')" @close="emit('close')">
    <GiftSummary v-bind="item" />
    <form class="flex flex-col gap-4" @submit.prevent="emit('send', message.trim())">
      <div class="field">
        <label class="label" for="ask-message">
          {{ t('reservations.ask.message') }}
          <span class="opt">{{ t('lists.form.optional') }}</span>
        </label>
        <textarea
          id="ask-message"
          v-model="message"
          class="textarea"
          :maxlength="MAX_LENGTH"
          aria-describedby="ask-hint"
        ></textarea>
        <span id="ask-hint" class="hint">
          {{ t('reservations.ask.hint', { count: message.length, max: MAX_LENGTH }) }}
        </span>
      </div>
      <div class="banner banner-warning" role="note">
        <TriangleAlert class="icon" aria-hidden="true" />
        <div>
          <strong>{{ t('reservations.ask.noticeTitle') }}</strong>
          <p>{{ t('reservations.ask.noticeText') }}</p>
        </div>
      </div>
      <button type="submit" class="btn btn-primary btn-lg btn-block" :disabled="busy">
        {{ t('reservations.ask.send') }}
      </button>
    </form>
  </BaseDialog>
</template>
