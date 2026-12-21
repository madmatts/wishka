<script setup lang="ts">
import { Link2Off, RefreshCw, TriangleAlert } from '@lucide/vue'
import { useI18n } from 'vue-i18n'

/** The list isn't shared with me any more (design P5 giver-list-error), or it couldn't be loaded. */
defineProps<{ unavailable: boolean }>()
const emit = defineEmits<{ retry: [] }>()

const { t } = useI18n()
</script>

<template>
  <div v-if="unavailable" class="empty my-auto" data-testid="shared-unavailable">
    <div class="empty-art bg-neutral-100 text-neutral-600" aria-hidden="true">
      <Link2Off class="icon icon-xl" />
    </div>
    <h2 class="t-h2">{{ t('giver.list.unavailableTitle') }}</h2>
    <p class="t-body text-text-muted max-w-80">{{ t('giver.list.unavailableText') }}</p>
    <RouterLink :to="{ name: 'shared' }" class="btn btn-secondary btn-lg mt-2">
      {{ t('giver.list.backToShared') }}
    </RouterLink>
  </div>
  <div v-else class="banner banner-danger" role="alert">
    <TriangleAlert class="icon" aria-hidden="true" />
    <div class="flex-1">
      <strong>{{ t('lists.detail.errorTitle') }}</strong>
      <p>{{ t('lists.overview.errorText') }}</p>
      <div class="actions">
        <button type="button" class="btn btn-secondary" @click="emit('retry')">
          <RefreshCw class="icon" aria-hidden="true" />{{ t('lists.overview.retry') }}
        </button>
      </div>
    </div>
  </div>
</template>
