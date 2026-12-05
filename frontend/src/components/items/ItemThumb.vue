<script setup lang="ts">
import { Image } from '@lucide/vue'

withDefaults(defineProps<{ src: string | null; large?: boolean; muted?: boolean }>(), {
  large: false,
  muted: false,
})
</script>

<template>
  <!-- Decorative: the item's name is always next to it. Photos are our own copies, never hotlinked. -->
  <div
    class="thumb overflow-hidden"
    :class="{
      'thumb-lg': large,
      'bg-neutral-200 text-neutral-500': muted && !src,
      'bg-white': src,
    }"
    aria-hidden="true"
  >
    <img
      v-if="src"
      :src="src"
      alt=""
      class="max-h-full max-w-full object-contain"
      :class="{ 'opacity-60 grayscale': muted }"
      loading="lazy"
      decoding="async"
    />
    <Image v-else class="icon icon-xl" />
  </div>
</template>
