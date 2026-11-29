<script setup lang="ts">
import { ChevronDown, CircleAlert, Heart } from '@lucide/vue'
import { computed, nextTick } from 'vue'
import { useI18n } from 'vue-i18n'

import { useFormErrors } from '@/composables/useFormErrors'
import type { ItemPriority, ItemRequest, PreviewField } from '@/types/api'
import { CURRENCIES, parsePrice } from '@/utils/money'
import { isHttpUrl } from '@/utils/shop'
import { toRequest, type DraftImage, type ItemDraft } from './itemDraft'
import ItemPhotoField from './ItemPhotoField.vue'

/**
 * The item fields shared by "new item" and "edit item" (design P2 additem-* / item-edit). The submit button comes
 * from the parent through the `actions` slot, because it sits in a sticky bar on mobile.
 */
const props = withDefaults(
  defineProps<{
    /** Fields the shop page didn't give us: marked "fill in". */
    missing?: PreviewField[]
    /**
     * Where the link field goes: `top` = "Product link" above everything (after reading a shop page), `bottom` = "Shop
     * link" at the end (manual entry, editing), `none`.
     */
    linkPosition?: 'top' | 'bottom' | 'none'
    /** Manual entry: the link is optional and can be added later. */
    linkOptional?: boolean
    shopImage?: DraftImage | null
    idPrefix?: string
  }>(),
  {
    missing: () => [],
    linkPosition: 'none',
    linkOptional: false,
    shopImage: null,
    idPrefix: 'item',
  },
)
const emit = defineEmits<{ submit: [request: ItemRequest] }>()
const draft = defineModel<ItemDraft>({ required: true })

const { t } = useI18n()
const fields = ['name', 'url', 'price', 'currency', 'priority', 'description', 'note'] as const
const { fieldErrors, setField, reset, applyApiError } = useFormErrors(fields)

const PRIORITIES: ItemPriority[] = ['MUST_HAVE', 'NICE_TO_HAVE']
const id = (name: string) => `${props.idPrefix}-${name}`
const fillIn = computed(() => new Set(props.missing))

function validate(): boolean {
  reset()
  if (draft.value.name.trim() === '') {
    setField('name', 'validation.NotBlank')
  }
  if (Number.isNaN(parsePrice(draft.value.priceText))) {
    setField('price', 'items.form.priceInvalid')
  }
  if (draft.value.url.trim() !== '' && !isHttpUrl(draft.value.url)) {
    setField('url', 'items.form.urlInvalid')
  }
  return Object.values(fieldErrors.value).every((value) => !value)
}

async function onSubmit(): Promise<void> {
  if (!validate()) {
    await nextTick()
    document.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus()
    return
  }
  emit('submit', toRequest(draft.value))
}

defineExpose({ applyApiError })
</script>

<template>
  <form class="flex flex-col gap-5" novalidate @submit.prevent="onSubmit">
    <slot name="top" />
    <div v-if="linkPosition === 'top'" class="field">
      <label class="label" :for="id('url')">
        {{ t('items.add.urlLabel') }}
      </label>
      <input
        :id="id('url')"
        v-model="draft.url"
        class="input"
        :class="{ 'is-error': fieldErrors.url }"
        type="url"
        inputmode="url"
        autocomplete="off"
        :aria-invalid="fieldErrors.url ? 'true' : undefined"
        :aria-describedby="fieldErrors.url ? id('url-error') : true ? id('url-hint') : undefined"
      />
      <span v-if="fieldErrors.url" :id="id('url-error')" class="error-text">
        <CircleAlert class="icon icon-sm" aria-hidden="true" />{{ t(fieldErrors.url) }}
      </span>
      <span v-else-if="true" :id="id('url-hint')" class="hint">
        {{ t('items.add.urlHint') }}
      </span>
    </div>
    <slot name="afterLink" />
    <ItemPhotoField v-model="draft.image" :shop-image="shopImage" />

    <div class="field">
      <label class="label" :for="id('name')">
        {{ t('items.form.name') }}
        <span v-if="fillIn.has('NAME')" class="badge badge-warning">{{
          t('items.form.fillIn')
        }}</span>
      </label>
      <textarea
        :id="id('name')"
        v-model="draft.name"
        class="textarea min-h-18"
        :class="{ 'is-error': fieldErrors.name }"
        required
        maxlength="300"
        :placeholder="t('items.form.namePlaceholder')"
        :aria-invalid="fieldErrors.name ? 'true' : undefined"
        :aria-describedby="fieldErrors.name ? id('name-error') : undefined"
      ></textarea>
      <span v-if="fieldErrors.name" :id="id('name-error')" class="error-text">
        <CircleAlert class="icon icon-sm" aria-hidden="true" />{{ t(fieldErrors.name) }}
      </span>
    </div>

    <div class="flex items-start gap-3">
      <div class="field flex-1">
        <label class="label" :for="id('price')">
          {{ t('items.form.price') }}
          <span v-if="fillIn.has('PRICE')" class="badge badge-warning">
            {{ t('items.form.fillIn') }}
          </span>
        </label>
        <input
          :id="id('price')"
          v-model="draft.priceText"
          class="input"
          :class="{ 'is-error': fieldErrors.price }"
          inputmode="decimal"
          autocomplete="off"
          :placeholder="t('items.form.pricePlaceholder')"
          :aria-invalid="fieldErrors.price ? 'true' : undefined"
          :aria-describedby="fieldErrors.price ? id('price-error') : undefined"
        />
        <span v-if="fieldErrors.price" :id="id('price-error')" class="error-text">
          <CircleAlert class="icon icon-sm" aria-hidden="true" />{{ t(fieldErrors.price) }}
        </span>
      </div>
      <div class="field w-30">
        <label class="label" :for="id('currency')">{{ t('items.form.currency') }}</label>
        <div class="control">
          <select :id="id('currency')" v-model="draft.currency" class="select">
            <option v-for="code in CURRENCIES" :key="code" :value="code">{{ code }}</option>
          </select>
          <ChevronDown class="icon icon-end" aria-hidden="true" />
        </div>
      </div>
    </div>

    <fieldset class="m-0 border-0 p-0">
      <legend class="label mb-2">{{ t('items.form.priority') }}</legend>
      <div class="flex flex-wrap gap-2">
        <button
          v-for="priority in PRIORITIES"
          :key="priority"
          type="button"
          class="chip min-h-11"
          :aria-pressed="draft.priority === priority"
          @click="draft.priority = priority"
        >
          <Heart v-if="priority === 'MUST_HAVE'" class="icon icon-sm" aria-hidden="true" />
          {{ t(`items.priority.${priority}`) }}
        </button>
      </div>
    </fieldset>

    <div class="field">
      <label class="label" :for="id('description')">
        {{ t('items.form.description') }}
        <span class="opt">{{ t('items.form.descriptionHint') }}</span>
        <span v-if="fillIn.has('DESCRIPTION')" class="badge badge-warning">
          {{ t('items.form.fillIn') }}
        </span>
      </label>
      <textarea
        :id="id('description')"
        v-model="draft.description"
        class="textarea min-h-20"
        maxlength="2000"
      ></textarea>
    </div>

    <div class="field">
      <label class="label" :for="id('note')">
        {{ t('items.form.note') }} <span class="opt">{{ t('items.form.noteHint') }}</span>
      </label>
      <textarea
        :id="id('note')"
        v-model="draft.note"
        class="textarea min-h-16"
        maxlength="1000"
        :placeholder="t('items.form.notePlaceholder')"
      ></textarea>
    </div>

    <div v-if="linkPosition === 'bottom'" class="field">
      <label class="label" :for="id('url')">
        {{ t('items.form.link') }}
        <span v-if="linkOptional" class="opt">{{ t('items.form.linkOptional') }}</span>
      </label>
      <input
        :id="id('url')"
        v-model="draft.url"
        class="input"
        :class="{ 'is-error': fieldErrors.url }"
        type="url"
        inputmode="url"
        autocomplete="off"
        :aria-invalid="fieldErrors.url ? 'true' : undefined"
        :aria-describedby="
          fieldErrors.url ? id('url-error') : linkOptional ? id('url-hint') : undefined
        "
      />
      <span v-if="fieldErrors.url" :id="id('url-error')" class="error-text">
        <CircleAlert class="icon icon-sm" aria-hidden="true" />{{ t(fieldErrors.url) }}
      </span>
      <span v-else-if="linkOptional" :id="id('url-hint')" class="hint">
        {{ t('items.form.linkHint') }}
      </span>
    </div>

    <slot name="actions" />
  </form>
</template>
