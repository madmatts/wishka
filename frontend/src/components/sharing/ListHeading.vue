<script setup lang="ts">
import { useI18n } from 'vue-i18n'

import UserAvatar from '@/components/ui/UserAvatar.vue'
import OccasionBadge from '@/components/wishlists/OccasionBadge.vue'
import type { Occasion } from '@/types/api'

/** Whose list it is, its name and occasion (design P5 giver-list, public-list). */
withDefaults(
  defineProps<{
    list: {
      name: string
      ownerName: string
      occasion: Occasion | null
      occasionLabel: string | null
      occasionDate: string | null
    }
    /** The list name is this page's `h1`; otherwise the app shell already shows it. */
    withTitle?: boolean
    level?: 'h1' | 'h2'
  }>(),
  { withTitle: true, level: 'h2' },
)

const { t } = useI18n()
</script>

<template>
  <section class="flex items-center gap-3">
    <UserAvatar :name="list.ownerName" size="lg" />
    <div class="flex min-w-0 flex-col gap-1">
      <component :is="level" v-if="withTitle" class="t-h2 break-words">{{ list.name }}</component>
      <span class="t-caption">{{ t('giver.list.ownedBy', { name: list.ownerName }) }}</span>
      <OccasionBadge
        v-if="list.occasion || list.occasionLabel || list.occasionDate"
        :occasion="list.occasion"
        :label="list.occasionLabel"
        :date="list.occasionDate"
      />
    </div>
  </section>
</template>
