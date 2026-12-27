<script setup lang="ts">
import { BellRing, Download, X } from '@lucide/vue'
import { storeToRefs } from 'pinia'
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'

import BrandMark from '@/components/earlyaccess/BrandMark.vue'
import { useDismissible } from '@/composables/useDismissible'
import { usePushToggle } from '@/composables/usePushToggle'
import { canInstall, install } from '@/pwa/install'
import { useAuthStore } from '@/stores/auth'
import { usePushStore } from '@/stores/push'

/**
 * On the home screen, one at a time: install the app (Android), then turn on push (design P7). Each can be put away for
 * good; push stays available in the notification settings.
 */
const { t } = useI18n()
const { needsVerification } = storeToRefs(useAuthStore())
const { state } = storeToRefs(usePushStore())
const { busy, enable } = usePushToggle()
const { dismissed: installDismissed, dismiss: dismissInstall } = useDismissible('install')
const { dismissed: pushDismissed, dismiss: dismissPush } = useDismissible('push')

const hint = computed(() => {
  // The "confirm your email" banner comes first: before that there is nothing to notify about.
  if (needsVerification.value) {
    return null
  }
  if (canInstall.value && !installDismissed.value) {
    return 'install'
  }
  return (state.value === 'off' || state.value === 'needsInstall') && !pushDismissed.value
    ? 'push'
    : null
})
</script>

<template>
  <aside
    v-if="hint === 'install'"
    class="card bg-accent-50 border-accent-200 flex flex-col gap-3 p-4 lg:hidden"
    aria-labelledby="install-title"
    data-testid="install-card"
  >
    <div class="flex items-center gap-3">
      <span class="bg-accent-100 rounded-lg"><BrandMark :size="48" /></span>
      <div class="flex min-w-0 flex-1 flex-col">
        <h2 id="install-title" class="t-h3 text-base">{{ t('pwa.install.title') }}</h2>
        <p class="t-caption">{{ t('pwa.install.text') }}</p>
      </div>
      <button
        type="button"
        class="btn btn-ghost btn-icon -mt-2 -mr-2 self-start"
        :aria-label="t('common.close')"
        @click="dismissInstall"
      >
        <X class="icon" aria-hidden="true" />
      </button>
    </div>
    <button type="button" class="btn btn-primary btn-block" @click="install">
      <Download class="icon" aria-hidden="true" />{{ t('pwa.install.action') }}
    </button>
  </aside>

  <aside
    v-else-if="hint === 'push'"
    class="card flex flex-col gap-3 p-4 lg:flex-row lg:items-center lg:px-5"
    aria-labelledby="push-title"
    data-testid="push-card"
  >
    <div class="flex flex-1 items-start gap-3">
      <span class="thumb bg-primary-50 text-primary-700 size-10" aria-hidden="true">
        <BellRing class="icon" />
      </span>
      <div class="flex min-w-0 flex-1 flex-col gap-1">
        <h2 id="push-title" class="t-h3 text-base">{{ t('pwa.push.askTitle') }}</h2>
        <p class="t-caption">{{ t('pwa.push.askText') }}</p>
      </div>
    </div>
    <div class="flex gap-2">
      <RouterLink
        v-if="state === 'needsInstall'"
        :to="{ name: 'install-ios' }"
        class="btn btn-primary flex-1"
      >
        {{ t('pwa.push.showHow') }}
      </RouterLink>
      <button v-else type="button" class="btn btn-primary flex-1" :disabled="busy" @click="enable">
        {{ t('pwa.push.yes') }}
      </button>
      <button type="button" class="btn btn-ghost flex-1" @click="dismissPush">
        {{ t('pwa.push.notNow') }}
      </button>
    </div>
  </aside>
</template>
