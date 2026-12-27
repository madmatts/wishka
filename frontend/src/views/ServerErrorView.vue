<script setup lang="ts">
import { CircleAlert, RefreshCw } from '@lucide/vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'

import AuthLayout from '@/components/layout/AuthLayout.vue'
import ResultPanel from '@/components/ui/ResultPanel.vue'
import { safeRedirect } from '@/router'

/** The server can't say who is logged in, so no page of the app can be shown (design P8-error-500). */
const { t } = useI18n()
const route = useRoute()
const router = useRouter()

/** The router sends us back here if the server still doesn't work. */
function retry(): void {
  void router.replace(safeRedirect(route.query.redirect) ?? { name: 'items' })
}
</script>

<template>
  <AuthLayout>
    <ResultPanel :icon="CircleAlert" tone="neutral" :title="t('serverError.title')">
      <p class="t-body-lg text-text-muted">{{ t('serverError.text') }}</p>
      <template #actions>
        <button type="button" class="btn btn-primary btn-lg btn-block" @click="retry">
          <RefreshCw class="icon" aria-hidden="true" />{{ t('common.retry') }}
        </button>
      </template>
    </ResultPanel>
  </AuthLayout>
</template>
