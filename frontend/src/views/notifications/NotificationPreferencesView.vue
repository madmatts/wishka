<script setup lang="ts">
import { ChevronDown, RefreshCw, TriangleAlert } from '@lucide/vue'
import { onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'

import { notificationsApi } from '@/api/notifications'
import PushDeviceCard from '@/components/pwa/PushDeviceCard.vue'
import { useApiErrorToast } from '@/composables/useApiErrorToast'
import { DESKTOP_QUERY, useMediaQuery } from '@/composables/useMediaQuery'
import type { NotificationChannel, NotificationPreference } from '@/types/notifications'

/** Which event arrives where (design P7 prefs). Every switch saves at once. */
const CHANNELS: readonly NotificationChannel[] = ['email', 'inApp', 'push']

const { t } = useI18n()
const { showError } = useApiErrorToast()
const isDesktop = useMediaQuery(DESKTOP_QUERY)

const preferences = ref<NotificationPreference[] | null>(null)
const failed = ref(false)

async function load(): Promise<void> {
  failed.value = false
  try {
    preferences.value = (await notificationsApi.preferences()).preferences
  } catch {
    failed.value = true
  }
}
onMounted(load)

/**
 * Sends the whole row, one save after another, so two quick clicks in a row can't overtake each other. The switch moves
 * at once and goes back if saving fails.
 */
let saving: Promise<void> = Promise.resolve()

function toggle(preference: NotificationPreference, channel: NotificationChannel): void {
  preference[channel] = !preference[channel]
  saving = saving.then(async () => {
    try {
      await notificationsApi.savePreferences([{ ...preference }])
    } catch (error) {
      preference[channel] = !preference[channel]
      showError(error)
    }
  })
}

const eventName = (preference: NotificationPreference) => t(`preferences.event.${preference.type}`)

function summary(preference: NotificationPreference): string {
  const on = CHANNELS.filter((channel) => preference[channel])
  return on.length === 0
    ? t('preferences.nowhere')
    : on.map((channel) => t(`preferences.channel.${channel}`)).join(', ')
}
</script>

<template>
  <div class="flex max-w-215 flex-col gap-4 pb-8">
    <PushDeviceCard />
    <p class="t-caption">{{ t('preferences.intro') }}</p>

    <div v-if="failed" class="banner banner-danger" role="alert">
      <TriangleAlert class="icon" aria-hidden="true" />
      <div class="flex-1">
        <strong>{{ t('preferences.errorTitle') }}</strong>
        <div class="actions">
          <button type="button" class="btn btn-secondary" @click="load">
            <RefreshCw class="icon" aria-hidden="true" />{{ t('common.retry') }}
          </button>
        </div>
      </div>
    </div>

    <div v-else-if="!preferences" class="flex flex-col gap-2" aria-busy="true">
      <span class="sr-only" role="status">{{ t('common.loading') }}</span>
      <div v-for="n in 6" :key="n" class="skeleton h-14 w-full"></div>
    </div>

    <section v-else-if="isDesktop" class="section-card">
      <table class="w-full border-collapse">
        <thead>
          <tr>
            <th scope="col" class="t-label p-3 text-left">{{ t('preferences.eventColumn') }}</th>
            <th
              v-for="channel in CHANNELS"
              :key="channel"
              scope="col"
              class="t-label w-30 p-3 text-center"
            >
              {{ t(`preferences.channel.${channel}`) }}
            </th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="preference in preferences"
            :key="preference.type"
            class="border-border border-t"
          >
            <th scope="row" class="px-3 py-2.5 text-left font-medium">
              {{ eventName(preference) }}
            </th>
            <td v-for="channel in CHANNELS" :key="channel" class="text-center">
              <input
                type="checkbox"
                role="switch"
                class="switch"
                :checked="preference[channel]"
                :aria-label="
                  t('preferences.switchLabel', {
                    event: eventName(preference),
                    channel: t(`preferences.channel.${channel}`),
                  })
                "
                :data-testid="`${preference.type}-${channel}`"
                @change="toggle(preference, channel)"
              />
            </td>
          </tr>
        </tbody>
      </table>
    </section>

    <div v-else class="flex flex-col gap-2">
      <details v-for="preference in preferences" :key="preference.type" class="card group p-0">
        <summary class="flex min-h-14 cursor-pointer list-none items-center gap-3 px-4 py-3">
          <span class="flex min-w-0 flex-1 flex-col">
            <span class="t-label text-base">{{ eventName(preference) }}</span>
            <span class="t-caption">{{ summary(preference) }}</span>
          </span>
          <ChevronDown class="icon group-open:rotate-180" aria-hidden="true" />
        </summary>
        <div class="border-border flex flex-col border-t px-4 pb-2">
          <label
            v-for="channel in CHANNELS"
            :key="channel"
            class="flex min-h-11 items-center justify-between"
          >
            <span>{{ t(`preferences.channel.${channel}`) }}</span>
            <input
              type="checkbox"
              role="switch"
              class="switch"
              :checked="preference[channel]"
              :data-testid="`${preference.type}-${channel}`"
              @change="toggle(preference, channel)"
            />
          </label>
        </div>
      </details>
    </div>

    <p class="t-caption">{{ t('preferences.accountNote') }}</p>
  </div>
</template>
