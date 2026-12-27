<script setup lang="ts">
import { BellRing } from '@lucide/vue'
import { storeToRefs } from 'pinia'
import { useI18n } from 'vue-i18n'

import { usePushToggle } from '@/composables/usePushToggle'
import { usePushStore } from '@/stores/push'
import PushBlocked from './PushBlocked.vue'

/** Push on this device, above the table of preferences: without it the "Push" column does nothing here. */
const { t } = useI18n()
const { state } = storeToRefs(usePushStore())
const { busy, enable, disable } = usePushToggle()
</script>

<template>
  <PushBlocked v-if="state === 'blocked'" />
  <section
    v-else-if="state === 'off' || state === 'on' || state === 'needsInstall'"
    class="card flex flex-wrap items-center gap-3 p-4"
    aria-labelledby="push-device-title"
    data-testid="push-device"
  >
    <BellRing class="icon text-primary-700" aria-hidden="true" />
    <div class="flex min-w-48 flex-1 flex-col">
      <h2 id="push-device-title" class="t-label text-base">{{ t('pwa.push.deviceTitle') }}</h2>
      <p class="t-caption">
        {{
          state === 'on'
            ? t('pwa.push.deviceOn')
            : state === 'off'
              ? t('pwa.push.deviceOff')
              : t('pwa.push.deviceInstall')
        }}
      </p>
    </div>
    <RouterLink
      v-if="state === 'needsInstall'"
      :to="{ name: 'install-ios' }"
      class="btn btn-secondary"
    >
      {{ t('pwa.push.showHow') }}
    </RouterLink>
    <button
      v-else-if="state === 'off'"
      type="button"
      class="btn btn-primary"
      :disabled="busy"
      @click="enable"
    >
      {{ t('pwa.push.turnOn') }}
    </button>
    <button v-else type="button" class="btn btn-secondary" :disabled="busy" @click="disable">
      {{ t('pwa.push.turnOff') }}
    </button>
  </section>
</template>
