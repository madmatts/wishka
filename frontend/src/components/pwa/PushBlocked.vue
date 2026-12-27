<script setup lang="ts">
import { BellOff, RefreshCw } from '@lucide/vue'
import { useI18n } from 'vue-i18n'

import { usePushStore } from '@/stores/push'

/** Refused in the browser: only the user can undo it there (design P7 push-denied). */
const { t } = useI18n()
const push = usePushStore()
</script>

<template>
  <div class="banner banner-warning" data-testid="push-blocked">
    <BellOff class="icon" aria-hidden="true" />
    <div class="flex-1">
      <strong>{{ t('pwa.push.blockedTitle') }}</strong>
      <p>{{ t('pwa.push.blockedText') }}</p>
      <ol class="text-text my-2 flex list-decimal flex-col gap-1 pl-5">
        <li>{{ t('pwa.push.blockedStep1') }}</li>
        <li>{{ t('pwa.push.blockedStep2') }}</li>
        <li>{{ t('pwa.push.blockedStep3') }}</li>
      </ol>
      <p>{{ t('pwa.push.blockedRest') }}</p>
      <div class="actions">
        <button type="button" class="btn btn-secondary" @click="push.init()">
          <RefreshCw class="icon" aria-hidden="true" />{{ t('pwa.push.checkAgain') }}
        </button>
      </div>
    </div>
  </div>
</template>
