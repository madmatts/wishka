<script setup lang="ts">
import { ChevronRight, Trash2 } from '@lucide/vue'
import { useI18n } from 'vue-i18n'

const { t } = useI18n()
</script>

<template>
  <section class="section-card" aria-labelledby="profile-account-title">
    <h2 id="profile-account-title" class="t-h3">{{ t('account.title') }}</h2>
    <RouterLink
      :to="{ name: 'account-delete' }"
      class="flex min-h-11 items-center gap-3 text-danger-700 no-underline"
      data-testid="to-delete-account"
    >
      <span
        class="flex size-10 shrink-0 items-center justify-center rounded-md bg-danger-50"
        aria-hidden="true"
        ><Trash2 class="icon"
      /></span>
      <span class="flex flex-1 flex-col">
        <span class="t-label">{{ t('account.deleteLink') }}</span>
        <span class="t-caption">{{ t('account.deleteHint') }}</span>
      </span>
      <ChevronRight class="icon" aria-hidden="true" />
    </RouterLink>
  </section>
</template>
