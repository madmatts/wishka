<script setup lang="ts">
import { useI18n } from 'vue-i18n'

import { useLanguage } from '@/composables/useLanguage'

const { t } = useI18n()
const { locale, locales, changeLanguage } = useLanguage()
</script>

<template>
  <!-- Design P3b header: PL / EN pill, the current language pressed. -->
  <div
    class="flex rounded-full border border-border-strong p-0.5"
    role="group"
    :aria-label="t('common.language.label')"
  >
    <button
      v-for="code in locales"
      :key="code"
      type="button"
      class="btn btn-sm min-h-10 rounded-full"
      :class="locale === code ? 'bg-primary-50 text-primary-800' : 'bg-transparent'"
      :lang="code"
      :aria-pressed="locale === code"
      data-testid="language-switch"
      @click="changeLanguage(code)"
    >
      {{ code.toUpperCase() }}
    </button>
  </div>
</template>
