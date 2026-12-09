<script setup lang="ts">
import { shallowRef } from 'vue'

import EarlyAccessBenefits from '@/components/earlyaccess/EarlyAccessBenefits.vue'
import EarlyAccessForm from '@/components/earlyaccess/EarlyAccessForm.vue'
import EarlyAccessHero from '@/components/earlyaccess/EarlyAccessHero.vue'
import EarlyAccessLayout from '@/components/earlyaccess/EarlyAccessLayout.vue'
import EarlyAccessSent from '@/components/earlyaccess/EarlyAccessSent.vue'
import GiftPreviewCards from '@/components/earlyaccess/GiftPreviewCards.vue'
import { useEarlyAccessConfig } from '@/composables/useEarlyAccessConfig'

/** The public pre-launch page (Phase 3b): sign-up form, then "check your inbox". */
const { config } = useEarlyAccessConfig()
const signedUpEmail = shallowRef<string | null>(null)
</script>

<template>
  <EarlyAccessLayout>
    <EarlyAccessSent
      v-if="signedUpEmail"
      :email="signedUpEmail"
      :site-key="config?.turnstileSiteKey ?? null"
    />
    <template v-else>
      <EarlyAccessHero />
      <EarlyAccessBenefits />
      <EarlyAccessForm
        :site-key="config?.turnstileSiteKey ?? null"
        @signed-up="signedUpEmail = $event"
      />
    </template>
    <template #aside><GiftPreviewCards /></template>
  </EarlyAccessLayout>
</template>
