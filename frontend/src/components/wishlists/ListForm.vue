<script setup lang="ts">
import { CircleAlert } from '@lucide/vue'
import { ref, useTemplateRef } from 'vue'
import { useI18n } from 'vue-i18n'

import { ApiError } from '@/api/problem'
import type { Occasion, WishlistRequest } from '@/types/api'
import { type ListDraft, requestFromDraft } from './listDraft'
import { OCCASIONS } from './occasion'

/**
 * Create or edit a list (design P3 listform): name, occasion as icon tiles, optional own label and date. The
 * submit button lives in the `actions` slot so pages and dialogs place it themselves.
 */
const draft = defineModel<ListDraft>({ required: true })
const props = withDefaults(defineProps<{ idPrefix?: string }>(), { idPrefix: 'list' })
const emit = defineEmits<{ submit: [request: WishlistRequest] }>()

const { t } = useI18n()
const nameError = ref<string | null>(null)
const nameInput = useTemplateRef<HTMLInputElement>('nameInput')

function chooseOccasion(value: Occasion): void {
  draft.value = { ...draft.value, occasion: draft.value.occasion === value ? null : value }
}

function submit(): void {
  if (!draft.value.name.trim()) {
    nameError.value = t('lists.form.nameRequired')
    nameInput.value?.focus()
    return
  }
  nameError.value = null
  emit('submit', requestFromDraft(draft.value))
}

/** Shows a validation failure from the backend on the name field; returns the error code. */
function applyApiError(error: unknown): string | undefined {
  if (!(error instanceof ApiError)) {
    return undefined
  }
  if (error.code === 'VALIDATION_FAILED') {
    nameError.value = t('lists.form.nameRequired')
  }
  return error.code
}

defineExpose({ applyApiError })
const id = (field: string) => `${props.idPrefix}-${field}`
</script>

<template>
  <form class="flex flex-col gap-5" novalidate @submit.prevent="submit">
    <div v-if="nameError" class="banner banner-danger" role="alert">
      <CircleAlert class="icon" aria-hidden="true" />
      <div>
        <strong>{{ t('lists.form.fixName') }}</strong>
      </div>
    </div>
    <div class="field">
      <label class="label" :for="id('name')">{{ t('lists.form.name') }}</label>
      <input
        :id="id('name')"
        ref="nameInput"
        v-model="draft.name"
        class="input"
        :class="{ 'is-error': nameError }"
        type="text"
        maxlength="100"
        autocomplete="off"
        :aria-invalid="nameError ? 'true' : undefined"
        :aria-describedby="nameError ? id('name-error') : undefined"
      />
      <span v-if="nameError" :id="id('name-error')" class="error-text">
        <CircleAlert class="icon icon-sm" aria-hidden="true" />{{ nameError }}
      </span>
    </div>
    <fieldset class="m-0 border-0 p-0">
      <legend class="label mb-2">{{ t('lists.form.occasion') }}</legend>
      <div class="grid grid-cols-3 gap-2">
        <button
          v-for="entry in OCCASIONS"
          :key="entry.value"
          type="button"
          class="chip min-h-16 flex-col justify-center gap-1 rounded-md"
          :aria-pressed="draft.occasion === entry.value"
          @click="chooseOccasion(entry.value)"
        >
          <component :is="entry.icon" class="icon" aria-hidden="true" />
          <span class="text-center leading-tight whitespace-normal">
            {{ t(`lists.occasion.${entry.value}`) }}
          </span>
        </button>
      </div>
    </fieldset>
    <div class="field">
      <label class="label" :for="id('label')">
        {{ t('lists.form.label') }} <span class="opt">{{ t('lists.form.optional') }}</span>
      </label>
      <input
        :id="id('label')"
        v-model="draft.occasionLabel"
        class="input"
        type="text"
        maxlength="60"
        autocomplete="off"
        :aria-describedby="id('label-hint')"
      />
      <span :id="id('label-hint')" class="hint">{{ t('lists.form.labelHint') }}</span>
    </div>
    <div class="field">
      <label class="label" :for="id('date')">
        {{ t('lists.form.date') }} <span class="opt">{{ t('lists.form.optional') }}</span>
      </label>
      <input
        :id="id('date')"
        v-model="draft.occasionDate"
        class="input"
        type="date"
        :aria-describedby="id('date-hint')"
      />
      <span :id="id('date-hint')" class="hint">{{ t('lists.form.dateHint') }}</span>
    </div>
    <slot name="extra" />
    <slot name="actions" />
  </form>
</template>
