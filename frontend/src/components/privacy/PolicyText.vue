<script setup lang="ts">
import { appConfig } from '@/config'
import { LOCALE_STORAGE_KEY } from '@/i18n/locale'

/** Must match `SecurityConfig.SESSION_COOKIE` in the backend. */
const SESSION_COOKIE = 'WISHKA_SESSION'

defineProps<{
  keypath: string
  tag: 'p' | 'li'
  /** Policy contact address from the backend (`CONTACT_EMAIL`), never a literal in the dictionaries. */
  contactEmail: string
}>()
</script>

<template>
  <i18n-t :keypath="keypath" :tag="tag" scope="global">
    <template #appName>{{ appConfig.appName }}</template>
    <template #contactEmail>
      <a v-if="contactEmail" :href="`mailto:${contactEmail}`">{{ contactEmail }}</a>
    </template>
    <template #sessionCookie
      ><code>{{ SESSION_COOKIE }}</code></template
    >
    <template #localeKey
      ><code>{{ LOCALE_STORAGE_KEY }}</code></template
    >
  </i18n-t>
</template>
