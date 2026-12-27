<script setup lang="ts">
import { RefreshCw, WifiOff } from '@lucide/vue'
import { onBeforeUnmount, onMounted } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'

import AuthLayout from '@/components/layout/AuthLayout.vue'
import ResultPanel from '@/components/ui/ResultPanel.vue'
import { safeRedirect } from '@/router'

/** The app was opened without a connection, so we can't even tell who is logged in. */
const { t } = useI18n()
const route = useRoute()
const router = useRouter()

/** The router sends us back here if there is still no connection. */
function retry(): void {
  void router.replace(safeRedirect(route.query.redirect) ?? { name: 'items' })
}
onMounted(() => window.addEventListener('online', retry))
onBeforeUnmount(() => window.removeEventListener('online', retry))
</script>

<template>
  <AuthLayout>
    <ResultPanel :icon="WifiOff" tone="warning" :title="t('pwa.offline.title')">
      <p class="t-body-lg text-text-muted">{{ t('pwa.offline.text') }}</p>
      <template #actions>
        <button type="button" class="btn btn-primary btn-lg btn-block" @click="retry">
          <RefreshCw class="icon" aria-hidden="true" />{{ t('common.retry') }}
        </button>
      </template>
    </ResultPanel>
  </AuthLayout>
</template>
