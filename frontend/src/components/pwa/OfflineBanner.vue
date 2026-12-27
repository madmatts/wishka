<script setup lang="ts">
import { WifiOff } from '@lucide/vue'
import { useI18n } from 'vue-i18n'

import { useOnline } from '@/composables/useOnline'

/** Design P7 pwa-offline, but with no promise of saved data: we keep none (see src/sw.ts). */
const { t } = useI18n()
const online = useOnline()
</script>

<template>
  <div role="status">
    <div v-if="!online" class="banner banner-warning" data-testid="offline-banner">
      <WifiOff class="icon" aria-hidden="true" />
      <div>
        <strong>{{ t('pwa.offline.title') }}</strong>
        <p>{{ t('pwa.offline.text') }}</p>
      </div>
    </div>
  </div>
</template>
