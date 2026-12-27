<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'

import AuthLayout from '@/components/layout/AuthLayout.vue'
import PolicyText from '@/components/privacy/PolicyText.vue'
import { useEarlyAccessConfig } from '@/composables/useEarlyAccessConfig'

/** Bump together with the policy texts in `locales/*.json` (`privacy.*`). */
const LAST_UPDATED = new Date(2026, 11, 27)

const SECTIONS = [
  'controller',
  'earlyAccess',
  'account',
  'sharing',
  'links',
  'security',
  'processors',
  'retention',
  'cookies',
  'rights',
  'changes',
] as const

const { t, d, tm } = useI18n()
const { config } = useEarlyAccessConfig()
const contactEmail = computed(() => config.value?.contactEmail ?? '')

/** Keypaths of the paragraphs (or list items) in one part of a section; empty when the section has none. */
function keypaths(section: string, part: 'body' | 'items' | 'footer'): string[] {
  const base = `privacy.sections.${section}.${part}`
  const value: unknown = tm(base)
  return value && typeof value === 'object' ? Object.keys(value).map((key) => `${base}.${key}`) : []
}

const sections = computed(() =>
  SECTIONS.map((id) => ({
    id,
    body: keypaths(id, 'body'),
    items: keypaths(id, 'items'),
    footer: keypaths(id, 'footer'),
  })),
)
</script>

<template>
  <AuthLayout>
    <h1 class="t-h1">{{ t('privacy.title') }}</h1>
    <p class="t-caption text-text-muted">
      {{ t('privacy.updated', { date: d(LAST_UPDATED, 'long') }) }}
    </p>
    <PolicyText keypath="privacy.intro" tag="p" class="t-body" :contact-email="contactEmail" />
    <details class="section-card">
      <summary class="t-label flex min-h-11 cursor-pointer items-center">
        {{ t('privacy.contents', { count: sections.length }) }}
      </summary>
      <ol class="m-0 flex list-decimal flex-col pl-5">
        <li v-for="section in sections" :key="section.id">
          <a :href="`#privacy-${section.id}`" class="inline-flex min-h-11 items-center">{{
            t(`privacy.sections.${section.id}.title`)
          }}</a>
        </li>
      </ol>
    </details>
    <section
      v-for="section in sections"
      :key="section.id"
      class="flex flex-col gap-3"
      :aria-labelledby="`privacy-${section.id}`"
    >
      <h2 :id="`privacy-${section.id}`" class="t-h3">
        {{ t(`privacy.sections.${section.id}.title`) }}
      </h2>
      <PolicyText
        v-for="keypath in section.body"
        :key="keypath"
        :keypath="keypath"
        tag="p"
        class="t-body"
        :contact-email="contactEmail"
      />
      <ul v-if="section.items.length" class="t-body m-0 flex list-disc flex-col gap-1 pl-5">
        <PolicyText
          v-for="keypath in section.items"
          :key="keypath"
          :keypath="keypath"
          tag="li"
          :contact-email="contactEmail"
        />
      </ul>
      <PolicyText
        v-for="keypath in section.footer"
        :key="keypath"
        :keypath="keypath"
        tag="p"
        class="t-body"
        :contact-email="contactEmail"
      />
    </section>
  </AuthLayout>
</template>
