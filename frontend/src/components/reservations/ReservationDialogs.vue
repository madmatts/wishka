<script setup lang="ts">
import { MessageCircle, TriangleAlert } from '@lucide/vue'
import { ref } from 'vue'
import { useI18n } from 'vue-i18n'

import { ApiError } from '@/api/problem'
import { type ListSource, reservationsApi } from '@/api/reservations'
import BaseDialog from '@/components/ui/BaseDialog.vue'
import { localDate } from '@/components/wishlists/occasion'
import { useApiErrorToast } from '@/composables/useApiErrorToast'
import { useReservationsStore } from '@/stores/reservations'
import { useToastStore } from '@/stores/toast'
import type { GiftDetails } from '@/types/giver'
import AskReserverDialog from './AskReserverDialog.vue'
import ReserveDialog from './ReserveDialog.vue'

/**
 * The reserve and "ask the reserver" flows, shared by every page that shows someone else's gifts (design P6). Pages
 * call `reserve(item)` or `ask(item)` and reload on `changed`.
 */
const props = defineProps<{
  source: ListSource
  ownerName: string
  occasionDate: string | null
}>()
const emit = defineEmits<{ changed: [] }>()

type Step = 'reserve' | 'taken' | 'ask' | 'sent'

const { t, d } = useI18n()
const toast = useToastStore()
const store = useReservationsStore()
const { showError } = useApiErrorToast()
const item = ref<GiftDetails | null>(null)
const step = ref<Step>('reserve')
const busy = ref(false)

function open(gift: GiftDetails, first: Step): void {
  item.value = gift
  step.value = first
}

function close(): void {
  item.value = null
}

async function reserve(gift: GiftDetails, dueDate: string): Promise<void> {
  busy.value = true
  try {
    const { id } = await reservationsApi.reserve(props.source, gift.id, dueDate)
    close()
    toast.show(
      'success',
      'reservations.reserve.done',
      { date: d(localDate(dueDate), 'short') },
      { labelKey: 'common.undo', run: () => void undo(id) },
    )
    emit('changed')
  } catch (error) {
    if (error instanceof ApiError && error.code === 'RESERVATION_TAKEN') {
      step.value = 'taken'
      emit('changed')
    } else {
      failed(error)
    }
  } finally {
    busy.value = false
  }
}

async function undo(id: number): Promise<void> {
  try {
    await reservationsApi.cancel(id)
    toast.show('info', 'reservations.cancel.done')
  } catch (error) {
    showError(error)
  }
  store.changed()
  emit('changed')
}

async function send(gift: GiftDetails, message: string): Promise<void> {
  busy.value = true
  try {
    await reservationsApi.ask(props.source, gift.id, message)
    step.value = 'sent'
  } catch (error) {
    failed(error)
  } finally {
    busy.value = false
  }
}

/** The list no longer looks the way it's shown (404, 409): close and reload. Otherwise the dialog stays for a retry. */
function failed(error: unknown): void {
  showError(error)
  if (error instanceof ApiError && (error.status === 404 || error.status === 409)) {
    close()
    emit('changed')
  }
}

defineExpose({
  reserve: (gift: GiftDetails) => open(gift, 'reserve'),
  ask: (gift: GiftDetails) => open(gift, 'ask'),
})
</script>

<template>
  <template v-if="item">
    <ReserveDialog
      v-if="step === 'reserve'"
      :item="item"
      :owner-name="ownerName"
      :occasion-date="occasionDate"
      :busy="busy"
      @close="close"
      @reserve="reserve(item, $event)"
    />
    <BaseDialog v-else-if="step === 'taken'" :title="t('reservations.taken.title')" @close="close">
      <div class="banner banner-warning" role="alert">
        <TriangleAlert class="icon" aria-hidden="true" />
        <div>
          <p>{{ t('reservations.taken.text') }}</p>
        </div>
      </div>
      <div class="flex flex-col gap-2">
        <button type="button" class="btn btn-primary btn-lg btn-block" @click="step = 'ask'">
          <MessageCircle class="icon" aria-hidden="true" />{{ t('reservations.ask.title') }}
        </button>
        <button type="button" class="btn btn-ghost btn-block" @click="close">
          {{ t('reservations.taken.chooseOther') }}
        </button>
      </div>
    </BaseDialog>
    <AskReserverDialog
      v-else
      :item="item"
      :busy="busy"
      :sent="step === 'sent'"
      @close="close"
      @send="send(item, $event)"
    />
  </template>
</template>
