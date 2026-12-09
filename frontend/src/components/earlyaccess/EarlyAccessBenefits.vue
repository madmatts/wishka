<script setup lang="ts">
import { Link2, ShieldCheck, Users } from '@lucide/vue'
import { useI18n } from 'vue-i18n'

const { t } = useI18n()

const BENEFITS = [
  { key: 'paste', icon: Link2 },
  { key: 'share', icon: Users },
  { key: 'surprise', icon: ShieldCheck },
] as const
</script>

<template>
  <ul class="m-0 flex list-none flex-col gap-3 p-0">
    <li v-for="benefit in BENEFITS" :key="benefit.key" class="flex items-start gap-3">
      <span class="thumb size-9 bg-accent-100 text-accent-800">
        <component :is="benefit.icon" class="icon icon-sm" aria-hidden="true" />
      </span>
      <span class="t-body">{{ t(`earlyAccess.benefits.${benefit.key}`) }}</span>
    </li>
  </ul>
</template>
