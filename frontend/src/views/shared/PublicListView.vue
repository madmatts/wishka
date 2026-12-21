<script setup lang="ts">
import { Gift, Link2Off, RefreshCw, TriangleAlert } from '@lucide/vue'
import { storeToRefs } from 'pinia'
import { computed, ref, useTemplateRef, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'

import { ApiError } from '@/api/problem'
import { publicListsApi } from '@/api/sharing'
import VerifyEmailBanner from '@/components/layout/VerifyEmailBanner.vue'
import ReservationDialogs from '@/components/reservations/ReservationDialogs.vue'
import GiftCard from '@/components/sharing/GiftCard.vue'
import ListHeading from '@/components/sharing/ListHeading.vue'
import PublicLayout from '@/components/sharing/PublicLayout.vue'
import BaseDialog from '@/components/ui/BaseDialog.vue'
import { useAuthStore } from '@/stores/auth'
import type { PublicItem, PublicList, ReservationStatus } from '@/types/giver'

/**
 * A list opened through its public link (design P5 public-list). Read-only without an account with a confirmed email
 * (D-45). The logged-in owner is sent to their own owner view. Logged-out visitors are asked once per device whether the list is
 * theirs, before any item is shown (D-31).
 */
const NOT_MY_LIST_KEY = 'wishka.publicLinkAsked'

const props = defineProps<{ token: string }>()

const { t } = useI18n()
const router = useRouter()
const { isAuthenticated, needsVerification } = storeToRefs(useAuthStore())

const dialogs = useTemplateRef('dialogs')
const list = ref<PublicList | null>(null)
const problem = ref<'invalid' | 'failed' | null>(null)
const asked = ref(localStorage.getItem(NOT_MY_LIST_KEY) === '1')

const here = computed(() => `/l/${props.token}`)
const asking = computed(() => !isAuthenticated.value && !asked.value)
const canReserve = computed(() => isAuthenticated.value && !needsVerification.value)

async function load(): Promise<void> {
  list.value = null
  await refresh()
}

/** Loads the list again while the current one stays on screen. */
async function refresh(): Promise<void> {
  problem.value = null
  try {
    const view = await publicListsApi.view(props.token)
    if (view.viewerIsOwner) {
      await router.replace({
        name: 'list',
        params: { id: view.list.id },
        query: { from: 'link' },
      })
      return
    }
    list.value = view
  } catch (error) {
    problem.value = error instanceof ApiError && error.status === 404 ? 'invalid' : 'failed'
  }
}
watch(() => props.token, load, { immediate: true })

function status(item: PublicItem): ReservationStatus {
  if (item.reservedByYou) {
    return 'RESERVED_BY_YOU'
  }
  return item.reserved ? 'RESERVED' : 'AVAILABLE'
}

function notMyList(): void {
  asked.value = true
  localStorage.setItem(NOT_MY_LIST_KEY, '1')
}
</script>

<template>
  <PublicLayout :here="here">
    <div v-if="problem === 'invalid'" class="empty my-auto" data-testid="public-invalid">
      <div class="empty-art bg-neutral-100 text-neutral-600" aria-hidden="true">
        <Link2Off class="icon icon-xl" />
      </div>
      <h1 class="t-h2">{{ t('public.invalid.title') }}</h1>
      <p class="t-body text-text-muted max-w-80">{{ t('public.invalid.text') }}</p>
      <RouterLink :to="{ name: 'home' }" class="btn btn-secondary btn-lg mt-2">
        {{ t('public.invalid.about') }}
      </RouterLink>
    </div>

    <div v-else-if="problem === 'failed'" class="banner banner-danger" role="alert">
      <TriangleAlert class="icon" aria-hidden="true" />
      <div class="flex-1">
        <strong>{{ t('lists.detail.errorTitle') }}</strong>
        <p>{{ t('lists.overview.errorText') }}</p>
        <div class="actions">
          <button type="button" class="btn btn-secondary" @click="load">
            <RefreshCw class="icon" aria-hidden="true" />{{ t('lists.overview.retry') }}
          </button>
        </div>
      </div>
    </div>

    <div v-else-if="!list" class="flex flex-col gap-3" aria-busy="true">
      <span class="sr-only" role="status">{{ t('common.loading') }}</span>
      <div class="skeleton h-14 w-[70%]"></div>
      <div v-for="n in 3" :key="n" class="skeleton h-32 w-full"></div>
    </div>

    <template v-else>
      <ListHeading :list="list" level="h1" />

      <!-- Nothing about the items until we know the visitor isn't the owner (D-31). -->
      <template v-if="asking">
        <div v-for="n in 3" :key="n" class="skeleton h-32 w-full" aria-hidden="true"></div>
        <BaseDialog :title="t('public.ask.title')" persistent>
          <p class="t-body text-text-muted">{{ t('public.ask.text') }}</p>
          <div class="flex flex-col gap-2">
            <RouterLink
              :to="{ name: 'login', query: { redirect: here } }"
              class="btn btn-primary btn-lg btn-block"
            >
              {{ t('auth.login.submit') }}
            </RouterLink>
            <button
              type="button"
              class="btn btn-ghost btn-block"
              data-testid="not-my-list"
              @click="notMyList"
            >
              {{ t('public.ask.notMine') }}
            </button>
          </div>
          <p class="t-caption text-center">{{ t('public.ask.once') }}</p>
        </BaseDialog>
      </template>

      <template v-else>
        <template v-if="isAuthenticated">
          <VerifyEmailBanner />
          <p v-if="needsVerification" class="t-body" data-testid="confirm-to-reserve">
            {{ t('public.account.confirmFirst') }}
          </p>
        </template>
        <aside
          v-else
          class="card border-accent-200 bg-accent-50 flex items-start gap-3 px-3.5 py-3"
          data-testid="account-needed"
        >
          <Gift class="icon text-accent-700" aria-hidden="true" />
          <div class="flex flex-1 flex-col gap-2 lg:flex-row lg:items-center">
            <div class="flex flex-1 flex-col gap-1">
              <span class="t-label">{{ t('public.account.title') }}</span>
              <span class="t-caption">{{ t('public.account.text') }}</span>
            </div>
            <RouterLink
              :to="{ name: 'register', query: { redirect: here } }"
              class="btn btn-primary"
            >
              {{ t('public.account.register') }}
            </RouterLink>
            <RouterLink :to="{ name: 'login', query: { redirect: here } }" class="btn btn-ghost">
              {{ t('public.account.login') }}
            </RouterLink>
          </div>
        </aside>

        <p v-if="list.items.length === 0" class="t-body text-text-muted">
          {{ t('giver.list.empty') }}
        </p>
        <ul
          v-else
          class="m-0 grid list-none gap-3 p-0 lg:grid-cols-[repeat(auto-fill,minmax(20rem,1fr))] lg:gap-5"
        >
          <li v-for="item in list.items" :key="item.id">
            <GiftCard
              :item="item"
              :status="status(item)"
              :can-reserve="canReserve"
              @reserve="dialogs?.reserve(item)"
              @ask="dialogs?.ask(item)"
            />
          </li>
        </ul>
        <ReservationDialogs
          v-if="canReserve"
          ref="dialogs"
          :source="{ token }"
          :owner-name="list.ownerName"
          :occasion-date="list.occasionDate"
          @changed="refresh"
        />
      </template>
    </template>
  </PublicLayout>
</template>
