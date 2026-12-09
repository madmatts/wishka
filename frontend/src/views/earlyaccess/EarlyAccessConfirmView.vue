<script setup lang="ts">
import { CircleCheck, Clock, Share2 } from '@lucide/vue'
import { onMounted, shallowRef } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute } from 'vue-router'

import { earlyAccessApi } from '@/api/earlyAccess'
import EarlyAccessLayout from '@/components/earlyaccess/EarlyAccessLayout.vue'
import ResultPanel from '@/components/ui/ResultPanel.vue'
import { useShareLink } from '@/composables/useShareLink'
import { appConfig } from '@/config'

type State = 'confirming' | 'confirmed' | 'expired'

const { t } = useI18n()
const route = useRoute()
const { share } = useShareLink()
const state = shallowRef<State>('confirming')

onMounted(async () => {
  const token = typeof route.query.token === 'string' ? route.query.token : ''
  try {
    await earlyAccessApi.confirm(token)
    state.value = 'confirmed'
  } catch {
    state.value = 'expired'
  }
})

/** "Poleć rodzinie": the public sign-up page of this site. */
function recommend(): void {
  void share(window.location.origin, appConfig.appName)
}
</script>

<template>
  <EarlyAccessLayout>
    <p v-if="state === 'confirming'" class="flex items-center gap-3" role="status">
      <span class="spinner text-primary" aria-hidden="true"></span
      >{{ t('earlyAccess.confirm.confirming') }}
    </p>

    <ResultPanel
      v-else-if="state === 'confirmed'"
      :icon="CircleCheck"
      tone="success"
      :title="t('earlyAccess.confirm.title')"
    >
      <p class="t-body-lg max-w-xs text-text-muted">{{ t('earlyAccess.confirm.text') }}</p>
      <p class="t-caption">{{ t('earlyAccess.confirm.familyHint') }}</p>
      <template #actions>
        <button
          type="button"
          class="btn btn-primary btn-lg btn-block"
          data-testid="early-access-share"
          @click="recommend"
        >
          <Share2 class="icon" aria-hidden="true" />{{ t('earlyAccess.confirm.share') }}
        </button>
      </template>
    </ResultPanel>

    <ResultPanel v-else :icon="Clock" tone="warning" :title="t('earlyAccess.expired.title')">
      <p class="t-body-lg max-w-xs text-text-muted">{{ t('earlyAccess.expired.text') }}</p>
      <template #actions>
        <RouterLink :to="{ name: 'early-access' }" class="btn btn-primary btn-lg btn-block">
          {{ t('earlyAccess.expired.signUpAgain') }}
        </RouterLink>
      </template>
    </ResultPanel>
  </EarlyAccessLayout>
</template>
