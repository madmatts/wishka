<script setup lang="ts">
import { ChevronRight } from '@lucide/vue'
import { useI18n } from 'vue-i18n'

const { t } = useI18n()
</script>

<template>
  <section class="section-card" aria-labelledby="profile-notifications-title">
    <h2 id="profile-notifications-title" class="t-h3">{{ t('nav.notifications') }}</h2>
    <p class="t-caption">{{ t('preferences.cardText') }}</p>
    <RouterLink
      :to="{ name: 'notification-preferences' }"
      class="btn btn-secondary self-start"
      data-testid="to-preferences"
    >
      {{ t('notifications.settings') }}<ChevronRight class="icon" aria-hidden="true" />
    </RouterLink>
  </section>
</template>
