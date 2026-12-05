<script setup lang="ts">
import type { Component } from 'vue'

withDefaults(
  defineProps<{
    icon: Component
    tone?: 'primary' | 'success' | 'warning' | 'info' | 'accent'
    title: string
  }>(),
  { tone: 'primary' },
)

const TONES = {
  primary: 'bg-primary-50 text-primary-700',
  success: 'bg-success-50 text-success-700',
  warning: 'bg-warning-50 text-warning-700',
  info: 'bg-info-50 text-info-700',
  accent: 'bg-accent-100 text-accent-800',
} as const
</script>

<template>
  <!-- Result screens (design P1 auth, P3b early access): check inbox, done, link expired. -->
  <section class="flex flex-col items-center gap-4 text-center">
    <span class="result-art" :class="TONES[tone]"
      ><component :is="icon" class="icon" aria-hidden="true"
    /></span>
    <h1 class="t-h1">{{ title }}</h1>
    <slot />
    <div class="mt-2 flex w-full flex-col gap-2">
      <slot name="actions" />
    </div>
  </section>
</template>
