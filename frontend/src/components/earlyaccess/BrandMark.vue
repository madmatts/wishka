<script setup lang="ts">
withDefaults(defineProps<{ size?: number }>(), { size: 30 })
</script>

<template>
  <!-- Logo mark from the design (P0 brand foundations); decorative, the wordmark next to it carries the name. -->
  <svg :width="size" :height="size" viewBox="0 0 48 48" aria-hidden="true">
    <path
      d="M17 25C18 19 21 15 25 11M31 27C30 21 28 16 25 11"
      fill="none"
      stroke="#741B3C"
      stroke-width="2.6"
      stroke-linecap="round"
    />
    <path d="M25 11c3.5-4 9.5-4 12-.5-3.5 3.2-9 3.4-12 .5z" fill="#F0A52C" />
    <circle cx="16.5" cy="31.5" r="7.5" fill="#AE2A57" />
    <circle cx="31.5" cy="33" r="7.5" fill="#CB4370" />
  </svg>
</template>
