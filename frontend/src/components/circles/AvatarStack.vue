<script setup lang="ts">
import { computed } from 'vue'

import UserAvatar from '@/components/ui/UserAvatar.vue'

/** Up to three member initials plus "+N" (design P4 circles). Decorative: the count is said in words next to it. */
const props = defineProps<{ names: string[]; total: number }>()

const shown = computed(() => props.names.slice(0, 3))
const rest = computed(() => Math.max(0, props.total - shown.value.length))
</script>

<template>
  <div class="flex" aria-hidden="true">
    <UserAvatar
      v-for="(name, index) in shown"
      :key="index"
      :name="name"
      size="sm"
      :class="{ '-ml-2': index > 0, 'avatar-alt': index % 2 === 1 }"
    />
    <span v-if="rest > 0" class="avatar avatar-sm bg-neutral-200 text-neutral-700 -ml-2">
      +{{ rest }}
    </span>
  </div>
</template>
