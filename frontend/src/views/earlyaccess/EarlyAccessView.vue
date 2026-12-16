<script setup lang="ts">
import { shallowRef } from 'vue'
import { useI18n } from 'vue-i18n'

import EarlyAccessBenefits from '@/components/earlyaccess/EarlyAccessBenefits.vue'
import EarlyAccessForm from '@/components/earlyaccess/EarlyAccessForm.vue'
import EarlyAccessHero from '@/components/earlyaccess/EarlyAccessHero.vue'
import EarlyAccessLayout from '@/components/earlyaccess/EarlyAccessLayout.vue'
import EarlyAccessSent from '@/components/earlyaccess/EarlyAccessSent.vue'
import GiftPreviewCards from '@/components/earlyaccess/GiftPreviewCards.vue'
import PhoneMockup from '@/components/earlyaccess/PhoneMockup.vue'
import { useEarlyAccessConfig } from '@/composables/useEarlyAccessConfig'

/** The public pre-launch page (Phase 3b): sign-up form, then "check your inbox". */
const { t } = useI18n()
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
    <template #aside>
      <!-- Decorative app preview: the whole figure, caption included, is hidden from assistive technology. -->
      <figure
        class="m-0 flex flex-col items-center gap-3"
        aria-hidden="true"
        inert
        data-testid="app-preview"
      >
        <PhoneMockup><GiftPreviewCards /></PhoneMockup>
        <figcaption class="t-caption">{{ t('earlyAccess.preview.caption') }}</figcaption>
      </figure>
    </template>
  </EarlyAccessLayout>
</template>
