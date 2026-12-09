<script setup lang="ts">
import { CircleAlert, X } from '@lucide/vue'
import { onMounted, shallowRef } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute } from 'vue-router'

import { earlyAccessApi } from '@/api/earlyAccess'
import EarlyAccessLayout from '@/components/earlyaccess/EarlyAccessLayout.vue'
import ResultPanel from '@/components/ui/ResultPanel.vue'

type State = 'working' | 'done' | 'failed'

const { t } = useI18n()
const route = useRoute()
const state = shallowRef<State>('working')

/** The backend answers 204 even for a used link, so only a network or server problem ends up as "failed". */
async function unsubscribe(): Promise<void> {
  state.value = 'working'
  const token = typeof route.query.token === 'string' ? route.query.token : ''
  try {
    await earlyAccessApi.unsubscribe(token)
    state.value = 'done'
  } catch {
    state.value = 'failed'
  }
}

onMounted(unsubscribe)
</script>

<template>
  <EarlyAccessLayout>
    <p v-if="state === 'working'" class="flex items-center gap-3" role="status">
      <span class="spinner text-primary" aria-hidden="true"></span
      >{{ t('earlyAccess.unsubscribe.working') }}
    </p>

    <ResultPanel
      v-else-if="state === 'done'"
      :icon="X"
      tone="accent"
      :title="t('earlyAccess.unsubscribe.title')"
    >
      <p class="t-body-lg max-w-xs text-text-muted">{{ t('earlyAccess.unsubscribe.text') }}</p>
      <template #actions>
        <RouterLink :to="{ name: 'early-access' }" class="btn btn-ghost btn-block">
          {{ t('earlyAccess.unsubscribe.signUpAgain') }}
        </RouterLink>
      </template>
    </ResultPanel>

    <ResultPanel
      v-else
      :icon="CircleAlert"
      tone="warning"
      :title="t('earlyAccess.serverError.title')"
    >
      <p class="t-body-lg max-w-xs text-text-muted">{{ t('earlyAccess.unsubscribe.failed') }}</p>
      <template #actions>
        <button type="button" class="btn btn-primary btn-lg btn-block" @click="unsubscribe">
          {{ t('earlyAccess.serverError.retry') }}
        </button>
      </template>
    </ResultPanel>
  </EarlyAccessLayout>
</template>
