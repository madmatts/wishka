<script setup lang="ts">
import { Compass } from '@lucide/vue'
import { storeToRefs } from 'pinia'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'

import AuthLayout from '@/components/layout/AuthLayout.vue'
import ResultPanel from '@/components/ui/ResultPanel.vue'
import { useAuthStore } from '@/stores/auth'

const { t } = useI18n()
const router = useRouter()
const { isAuthenticated } = storeToRefs(useAuthStore())
/** Opened from a link outside the app, there is nothing to go back to. */
const canGoBack = Boolean(router.options.history.state.back)
</script>

<template>
  <!-- Design P8-error-404 -->
  <AuthLayout>
    <ResultPanel
      :icon="Compass"
      tone="neutral"
      :overline="t('notFound.code')"
      :title="t('notFound.title')"
    >
      <p class="t-body-lg text-text-muted">{{ t('notFound.text') }}</p>
      <template #actions>
        <RouterLink
          :to="{ name: isAuthenticated ? 'items' : 'home' }"
          class="btn btn-primary btn-lg btn-block"
        >
          {{ isAuthenticated ? t('notFound.toItems') : t('notFound.backHome') }}
        </RouterLink>
        <button
          v-if="canGoBack"
          type="button"
          class="btn btn-ghost btn-block"
          @click="router.back()"
        >
          {{ t('notFound.back') }}
        </button>
      </template>
    </ResultPanel>
  </AuthLayout>
</template>
