<script setup lang="ts">
import { CircleCheck } from '@lucide/vue'
import { useI18n } from 'vue-i18n'

import AuthLayout from '@/components/layout/AuthLayout.vue'
import ResultPanel from '@/components/ui/ResultPanel.vue'

const { t } = useI18n()
</script>

<template>
  <!-- Design P8-delete-done. Without the address: nothing about the person stays in this browser either. -->
  <AuthLayout>
    <ResultPanel :icon="CircleCheck" tone="success" :title="t('account.deleted.title')">
      <p class="t-body-lg text-text-muted">{{ t('account.deleted.text') }}</p>
      <template #actions>
        <RouterLink :to="{ name: 'home' }" class="btn btn-primary btn-lg btn-block">
          {{ t('account.deleted.home') }}
        </RouterLink>
      </template>
    </ResultPanel>
  </AuthLayout>
</template>
