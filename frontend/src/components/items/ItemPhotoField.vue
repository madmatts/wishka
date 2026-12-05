<script setup lang="ts">
import { Check, Image, Upload, X } from '@lucide/vue'
import { ref, useTemplateRef } from 'vue'
import { useI18n } from 'vue-i18n'

import { itemsApi } from '@/api/items'
import { ApiError } from '@/api/problem'
import BaseDialog from '@/components/ui/BaseDialog.vue'
import type { DraftImage } from './itemDraft'
import ItemThumb from './ItemThumb.vue'

const MAX_UPLOAD_MB = 10

/**
 * The item's photo (design P2 additem-photo): the one we copied from the shop, an own upload, or none.
 * Uploads are checked and resized by the backend; this only sends the file.
 */
const props = defineProps<{ shopImage: DraftImage | null }>()
const model = defineModel<DraftImage | null>({ required: true })

const { t, te } = useI18n()
const sheetOpen = ref(false)
const uploading = ref(false)
const error = ref<string | null>(null)
const fileInput = useTemplateRef<HTMLInputElement>('file')

function openPicker(): void {
  sheetOpen.value = false
  fileInput.value?.click()
}

function startChange(): void {
  if (props.shopImage || model.value) {
    sheetOpen.value = true
  } else {
    openPicker()
  }
}

async function onFile(event: Event): Promise<void> {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) {
    return
  }
  error.value = null
  if (file.size > MAX_UPLOAD_MB * 1024 * 1024) {
    error.value = t('errors.IMAGE_TOO_LARGE', { maxMb: MAX_UPLOAD_MB })
    return
  }
  uploading.value = true
  try {
    const uploaded = await itemsApi.uploadImage(file)
    model.value = { id: uploaded.id, url: uploaded.url }
  } catch (cause) {
    const code = cause instanceof ApiError ? cause.code : 'INTERNAL'
    const params = cause instanceof ApiError ? cause.params : {}
    error.value = t(te(`errors.${code}`) ? `errors.${code}` : 'errors.INTERNAL', params)
  } finally {
    uploading.value = false
  }
}

function useShop(): void {
  model.value = props.shopImage
  sheetOpen.value = false
}

function clear(): void {
  model.value = null
  sheetOpen.value = false
}
</script>

<template>
  <div class="flex flex-col gap-2">
    <div v-if="model" class="flex items-center gap-3">
      <ItemThumb :src="model.url" class="lg:size-30" />
      <div class="flex flex-1 flex-col gap-1">
        <span class="t-label">
          {{ model.id === shopImage?.id ? t('items.photo.fromShop') : t('items.photo.label') }}
        </span>
        <button
          type="button"
          class="btn btn-ghost btn-sm -ml-3 min-h-11 self-start"
          :disabled="uploading"
          @click="startChange"
        >
          {{ t('items.photo.change') }}
        </button>
      </div>
    </div>
    <button
      v-else
      type="button"
      class="btn btn-secondary btn-block min-h-14 border-dashed"
      :disabled="uploading"
      @click="startChange"
    >
      <Image class="icon" aria-hidden="true" />{{ t('items.photo.add') }}
    </button>
    <span v-if="uploading" class="t-caption flex items-center gap-2" role="status">
      <span class="spinner text-primary" aria-hidden="true"></span>{{ t('items.photo.uploading') }}
    </span>
    <span v-if="error" class="error-text" role="alert">{{ error }}</span>
    <input
      ref="file"
      type="file"
      class="sr-only"
      accept="image/jpeg,image/png,image/webp,image/gif"
      tabindex="-1"
      aria-hidden="true"
      data-testid="photo-input"
      @change="onFile"
    />

    <BaseDialog v-if="sheetOpen" :title="t('items.photo.sheetTitle')" @close="sheetOpen = false">
      <div class="rows">
        <button
          v-if="shopImage"
          type="button"
          class="row-item w-full border-0 bg-transparent text-left"
          @click="useShop"
        >
          <span class="lead"><Image class="icon" aria-hidden="true" /></span>
          <span class="t-body flex-1 font-semibold">{{ t('items.photo.useShop') }}</span>
          <Check v-if="model?.id === shopImage.id" class="icon" aria-hidden="true" />
        </button>
        <button
          type="button"
          class="row-item w-full border-0 bg-transparent text-left"
          @click="openPicker"
        >
          <span class="lead"><Upload class="icon" aria-hidden="true" /></span>
          <span class="flex flex-1 flex-col">
            <span class="t-body font-semibold">{{ t('items.photo.own') }}</span>
            <span class="t-caption">{{ t('items.photo.ownHint', { maxMb: MAX_UPLOAD_MB }) }}</span>
          </span>
        </button>
        <button
          type="button"
          class="row-item w-full border-0 bg-transparent text-left"
          @click="clear"
        >
          <span class="lead"><X class="icon" aria-hidden="true" /></span>
          <span class="t-body flex-1 font-semibold">{{ t('items.photo.none') }}</span>
        </button>
      </div>
    </BaseDialog>
  </div>
</template>
