<script setup lang="ts">
import { Link, Lock } from '@lucide/vue'
import { useI18n } from 'vue-i18n'

import type { WishlistSummary } from '@/types/api'
import OccasionBadge from './OccasionBadge.vue'

/** A list on the owner's overview (design P3 lists). Owner view: no reservation data (golden rule 1). */
defineProps<{ list: WishlistSummary }>()

const { t } = useI18n()
</script>

<template>
  <RouterLink
    :to="{ name: 'list', params: { id: list.id } }"
    class="card list-card"
    data-testid="list-card"
  >
    <OccasionBadge
      :occasion="list.occasion"
      :label="list.occasionLabel"
      :date="list.occasionDate"
    />
    <h2 class="t-h3">{{ list.name }}</h2>
    <div class="flex items-center justify-between gap-2">
      <span class="t-caption">
        {{ t('lists.overview.itemCount', { count: list.itemCount }, list.itemCount) }}
      </span>
      <span class="t-caption flex items-center gap-1">
        <template v-if="list.shareLink">
          <Link class="icon icon-sm" aria-hidden="true" />{{ t('lists.overview.publicLink') }}
        </template>
        <template v-else>
          <Lock class="icon icon-sm" aria-hidden="true" />{{ t('lists.overview.private') }}
        </template>
      </span>
    </div>
  </RouterLink>
</template>
