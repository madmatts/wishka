<script setup lang="ts">
import { Heart } from '@lucide/vue'
import { useI18n } from 'vue-i18n'

import type { ItemPriority } from '@/types/api'

defineProps<{ priority: ItemPriority }>()
const { t } = useI18n()
</script>

<template>
  <span v-if="priority === 'MUST_HAVE'" class="badge badge-primary">
    <Heart class="icon icon-sm" aria-hidden="true" />{{ t('items.priority.MUST_HAVE') }}
  </span>
  <span v-else class="badge badge-neutral">{{ t('items.priority.NICE_TO_HAVE') }}</span>
</template>
