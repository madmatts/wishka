<script setup lang="ts">
import { Copy, Link, Plus, RefreshCw, TriangleAlert, Unlink } from '@lucide/vue'
import { ref } from 'vue'
import { useI18n } from 'vue-i18n'

import BaseDialog from '@/components/ui/BaseDialog.vue'
import { useToastStore } from '@/stores/toast'
import type { ShareLink, SharedCircle } from '@/types/api'
import CircleShares from './CircleShares.vue'

/**
 * "Share list" (design P3 share): the public link (create, copy, regenerate with a warning, turn off). Above it,
 * one switch per circle (design P5 share-circles). Regenerate and turn off ask first, in the same dialog.
 */
const props = defineProps<{ wishlistId: number; shareLink: ShareLink | null; busy?: boolean }>()
const emit = defineEmits<{
  close: []
  create: []
  regenerate: []
  revoke: []
  circles: [sharedWith: SharedCircle[]]
}>()

const { t } = useI18n()
const toast = useToastStore()
const confirming = ref<'regenerate' | 'revoke' | null>(null)

async function copy(): Promise<void> {
  if (!props.shareLink) {
    return
  }
  try {
    await navigator.clipboard.writeText(props.shareLink.url)
    toast.show('success', 'common.linkCopied')
  } catch {
    toast.show('error', 'common.copyFailed')
  }
}

function confirm(): void {
  if (confirming.value === 'regenerate') {
    emit('regenerate')
  } else if (confirming.value === 'revoke') {
    emit('revoke')
  }
  confirming.value = null
}
</script>

<template>
  <BaseDialog
    v-if="confirming === 'regenerate'"
    :title="t('lists.share.regenerateTitle')"
    @close="confirming = null"
  >
    <div class="banner banner-warning">
      <TriangleAlert class="icon" aria-hidden="true" />
      <div>
        <strong>{{ t('lists.share.regenerateWarningTitle') }}</strong>
        <p>{{ t('lists.share.regenerateWarningText') }}</p>
      </div>
    </div>
    <div class="flex flex-col gap-2">
      <button
        type="button"
        class="btn btn-primary btn-lg btn-block"
        :disabled="busy"
        @click="confirm"
      >
        {{ t('lists.share.regenerateConfirm') }}
      </button>
      <button type="button" class="btn btn-ghost btn-block" @click="confirming = null">
        {{ t('common.cancel') }}
      </button>
    </div>
  </BaseDialog>
  <BaseDialog
    v-else-if="confirming === 'revoke'"
    :title="t('lists.share.revokeTitle')"
    @close="confirming = null"
  >
    <p class="t-body text-text-muted">{{ t('lists.share.revokeText') }}</p>
    <div class="flex flex-col gap-2">
      <button
        type="button"
        class="btn btn-danger btn-lg btn-block"
        :disabled="busy"
        @click="confirm"
      >
        {{ t('lists.share.revokeConfirm') }}
      </button>
      <button type="button" class="btn btn-ghost btn-block" @click="confirming = null">
        {{ t('common.cancel') }}
      </button>
    </div>
  </BaseDialog>
  <BaseDialog v-else :title="t('lists.share.title')" @close="emit('close')">
    <CircleShares :wishlist-id="wishlistId" @changed="emit('circles', $event)" />
    <hr class="border-border m-0 w-full border-t" />
    <section class="flex flex-col gap-3">
      <h3 class="t-label flex items-center gap-2">
        <Link class="icon" aria-hidden="true" />{{ t('lists.share.publicLink') }}
      </h3>
      <template v-if="shareLink">
        <div class="flex gap-2">
          <label class="sr-only" for="share-url">{{ t('lists.share.linkLabel') }}</label>
          <input
            id="share-url"
            class="input flex-1"
            readonly
            :value="shareLink.url"
            data-testid="share-url"
            @focus="($event.target as HTMLInputElement).select()"
          />
          <button type="button" class="btn btn-primary" @click="copy">
            <Copy class="icon" aria-hidden="true" />{{ t('lists.share.copy') }}
          </button>
        </div>
        <p class="t-caption">{{ t('lists.share.linkText') }}</p>
        <div class="flex gap-2">
          <button
            type="button"
            class="btn btn-ghost flex-1"
            :disabled="busy"
            @click="confirming = 'regenerate'"
          >
            <RefreshCw class="icon" aria-hidden="true" />{{ t('lists.share.regenerate') }}
          </button>
          <button
            type="button"
            class="btn btn-ghost text-danger-700 flex-1"
            :disabled="busy"
            @click="confirming = 'revoke'"
          >
            <Unlink class="icon" aria-hidden="true" />{{ t('lists.share.revoke') }}
          </button>
        </div>
      </template>
      <template v-else>
        <p class="t-caption">{{ t('lists.share.noLinkText') }}</p>
        <button
          type="button"
          class="btn btn-secondary btn-block"
          :disabled="busy"
          data-testid="share-create"
          @click="emit('create')"
        >
          <Plus class="icon" aria-hidden="true" />{{ t('lists.share.create') }}
        </button>
      </template>
    </section>
  </BaseDialog>
</template>
