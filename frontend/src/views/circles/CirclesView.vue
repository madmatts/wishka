<script setup lang="ts">
import { ChevronRight, Info, LogOut, Plus, RefreshCw, TriangleAlert, Users } from '@lucide/vue'
import { computed, ref, useTemplateRef, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'

import { circlesApi, memberCirclesApi } from '@/api/circles'
import { ApiError } from '@/api/problem'
import AvatarStack from '@/components/circles/AvatarStack.vue'
import CircleNameDialog from '@/components/circles/CircleNameDialog.vue'
import ConfirmDialog from '@/components/profile/ConfirmDialog.vue'
import UserAvatar from '@/components/ui/UserAvatar.vue'
import { useApiErrorToast } from '@/composables/useApiErrorToast'
import { DESKTOP_QUERY, useMediaQuery } from '@/composables/useMediaQuery'
import { useCirclesStore } from '@/stores/circles'
import { useToastStore } from '@/stores/toast'
import type { MemberCircleSummary, OwnerCircleList } from '@/types/api'

/**
 * Circles (design P4): "My circles" (my private audiences, max 5) and "Circles I'm in" (other people's circles I
 * joined). Being in someone's circle gives no rights to their lists or circles (CLAUDE.md §1.2).
 */
const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const toast = useToastStore()
const circlesStore = useCirclesStore()
const { showError } = useApiErrorToast()
const isDesktop = useMediaQuery(DESKTOP_QUERY)

type Tab = 'mine' | 'member'
const tab = computed<Tab>(() => (route.query.tab === 'member' ? 'member' : 'mine'))

const owned = ref<OwnerCircleList | null>(null)
const memberOf = ref<MemberCircleSummary[] | null>(null)
const failed = ref(false)
const creating = ref(false)
const saving = ref(false)
const leaving = ref<MemberCircleSummary | null>(null)
const nameDialog = useTemplateRef<InstanceType<typeof CircleNameDialog>>('nameDialog')

const atLimit = computed(() => !!owned.value && owned.value.circles.length >= owned.value.max)

async function load(): Promise<void> {
  failed.value = false
  try {
    if (tab.value === 'mine') {
      owned.value = await circlesApi.list()
      circlesStore.setCount(owned.value.circles.length)
    } else {
      memberOf.value = (await memberCirclesApi.list()).circles
    }
  } catch {
    failed.value = true
  }
}
watch(tab, load, { immediate: true })

const loading = computed(
  () => !failed.value && (tab.value === 'mine' ? owned.value === null : memberOf.value === null),
)

function selectTab(next: Tab): void {
  void router.replace({ query: next === 'member' ? { tab: 'member' } : {} })
}

async function create(name: string): Promise<void> {
  saving.value = true
  try {
    const created = await circlesApi.create(name)
    toast.show('success', 'circles.toast.created', { name: created.name })
    creating.value = false
    await router.push({ name: 'circle', params: { id: created.id } })
  } catch (error) {
    if (error instanceof ApiError && error.code === 'VALIDATION_FAILED') {
      nameDialog.value?.setError(t('circles.form.nameRequired'))
    } else {
      showError(error)
      creating.value = false
      await load()
    }
  } finally {
    saving.value = false
  }
}

async function confirmLeave(): Promise<void> {
  const circle = leaving.value
  if (!circle) {
    return
  }
  saving.value = true
  try {
    await memberCirclesApi.leave(circle.id)
    toast.show('success', 'circles.memberOf.left', { name: circle.name })
    leaving.value = null
    await load()
  } catch (error) {
    showError(error)
  } finally {
    saving.value = false
  }
}

/** "Tadeusz, Marta Wiśniewska i 3 inne osoby" (design P4 memberof). */
function othersText(circle: MemberCircleSummary): string {
  const names = circle.otherMembers.map((person) => person.displayName)
  if (names.length === 0) {
    return t('circles.memberOf.noOthers')
  }
  if (names.length <= 3) {
    return t('circles.memberOf.others', { names: names.join(', ') })
  }
  const rest = names.length - 2
  return t(
    'circles.memberOf.othersMore',
    { names: names.slice(0, 2).join(', '), count: rest },
    rest,
  )
}
</script>

<template>
  <Teleport v-if="isDesktop && tab === 'mine' && owned" defer to="#page-actions">
    <button type="button" class="btn btn-primary" :disabled="atLimit" @click="creating = true">
      <Plus class="icon" aria-hidden="true" />{{ t('circles.overview.new') }}
    </button>
  </Teleport>

  <div class="flex flex-col gap-5 lg:max-w-200">
    <div class="tabs" role="tablist" :aria-label="t('nav.circles')">
      <button
        type="button"
        class="tab"
        role="tab"
        :aria-selected="tab === 'mine'"
        data-testid="tab-mine"
        @click="selectTab('mine')"
      >
        {{ t('circles.tabs.mine') }}
      </button>
      <button
        type="button"
        class="tab"
        role="tab"
        :aria-selected="tab === 'member'"
        data-testid="tab-member"
        @click="selectTab('member')"
      >
        {{ t('circles.tabs.member') }}
      </button>
    </div>

    <div v-if="loading" class="flex flex-col gap-3" aria-busy="true">
      <span class="sr-only" role="status">{{ t('common.loading') }}</span>
      <div v-for="n in 3" :key="n" class="skeleton h-18 w-full"></div>
    </div>

    <div v-else-if="failed" class="banner banner-danger" role="alert">
      <TriangleAlert class="icon" aria-hidden="true" />
      <div class="flex-1">
        <strong>{{ t('circles.overview.errorTitle') }}</strong>
        <p>{{ t('lists.overview.errorText') }}</p>
        <div class="actions">
          <button type="button" class="btn btn-secondary" @click="load">
            <RefreshCw class="icon" aria-hidden="true" />{{ t('lists.overview.retry') }}
          </button>
        </div>
      </div>
    </div>

    <!-- My circles -->
    <template v-else-if="tab === 'mine' && owned">
      <div v-if="owned.circles.length === 0" class="empty my-auto" data-testid="circles-empty">
        <div class="empty-art bg-primary-50 text-primary-700" aria-hidden="true">
          <Users class="icon icon-xl" />
        </div>
        <h2 class="t-h2">{{ t('circles.overview.emptyTitle') }}</h2>
        <p class="t-body text-text-muted max-w-80">{{ t('circles.overview.emptyText') }}</p>
        <button
          type="button"
          class="btn btn-primary btn-lg btn-block lg:w-auto"
          @click="creating = true"
        >
          <Plus class="icon" aria-hidden="true" />{{ t('circles.overview.new') }}
        </button>
      </div>

      <template v-else>
        <div class="flex flex-col gap-2">
          <div class="flex items-center justify-between">
            <span class="t-label">{{ t('circles.overview.used') }}</span>
            <span
              class="t-label"
              :aria-label="
                t('circles.overview.usedOf', { count: owned.circles.length, max: owned.max })
              "
              data-testid="circles-usage"
            >
              {{ owned.circles.length }} / {{ owned.max }}
            </span>
          </div>
          <div class="flex gap-1" aria-hidden="true">
            <span
              v-for="n in owned.max"
              :key="n"
              class="h-1.5 flex-1 rounded-full"
              :class="n <= owned.circles.length ? 'bg-primary' : 'bg-neutral-200'"
            ></span>
          </div>
        </div>

        <div class="flex flex-col gap-3">
          <RouterLink
            v-for="circle in owned.circles"
            :key="circle.id"
            :to="{ name: 'circle', params: { id: circle.id } }"
            class="card flex items-center gap-3 px-4 py-3.5 text-inherit no-underline"
            data-testid="circle-card"
          >
            <span class="thumb size-11 bg-primary-50 text-primary-700" aria-hidden="true">
              <Users class="icon" />
            </span>
            <span class="flex flex-1 flex-col">
              <span class="t-h3 text-base">{{ circle.name }}</span>
              <span class="t-caption">
                {{
                  t('circles.overview.people', { count: circle.memberCount }, circle.memberCount)
                }}
              </span>
            </span>
            <AvatarStack :names="circle.memberPreview" :total="circle.memberCount" />
            <ChevronRight class="icon text-text-muted" aria-hidden="true" />
          </RouterLink>
        </div>

        <button
          v-if="!isDesktop"
          type="button"
          class="btn btn-primary btn-lg btn-block"
          :disabled="atLimit"
          :aria-describedby="atLimit ? 'circles-limit' : undefined"
          @click="creating = true"
        >
          <Plus class="icon" aria-hidden="true" />{{ t('circles.overview.new') }}
        </button>
        <p
          v-if="atLimit"
          id="circles-limit"
          class="t-caption flex gap-2"
          data-testid="circles-limit"
        >
          <Info class="icon icon-sm shrink-0" aria-hidden="true" />
          {{ t('circles.overview.limit', { max: owned.max }) }}
        </p>
        <p class="t-caption flex gap-2">
          <Info class="icon icon-sm shrink-0" aria-hidden="true" />{{ t('circles.overview.about') }}
        </p>
      </template>
    </template>

    <!-- Circles I'm in -->
    <template v-else-if="tab === 'member' && memberOf">
      <div v-if="memberOf.length === 0" class="empty my-auto" data-testid="member-empty">
        <div class="empty-art bg-accent-100 text-accent-700" aria-hidden="true">
          <Users class="icon icon-xl" />
        </div>
        <h2 class="t-h2">{{ t('circles.memberOf.emptyTitle') }}</h2>
        <p class="t-body text-text-muted max-w-80">{{ t('circles.memberOf.emptyText') }}</p>
      </div>
      <div v-else class="flex flex-col gap-3">
        <article
          v-for="circle in memberOf"
          :key="circle.id"
          class="card flex flex-col gap-3 p-4"
          data-testid="member-circle"
        >
          <div class="flex items-center gap-3">
            <UserAvatar :name="circle.owner.displayName" />
            <span class="flex flex-1 flex-col">
              <span class="t-h3 text-base">{{ circle.name }}</span>
              <span class="t-caption">
                {{ t('circles.memberOf.ownedBy', { name: circle.owner.displayName }) }}
              </span>
            </span>
          </div>
          <p class="t-caption">{{ othersText(circle) }}</p>
          <div class="flex gap-2">
            <RouterLink :to="{ name: 'shared' }" class="btn btn-secondary flex-1">
              {{ t('circles.memberOf.seeLists') }}
            </RouterLink>
            <button type="button" class="btn btn-ghost flex-1" @click="leaving = circle">
              <LogOut class="icon" aria-hidden="true" />{{ t('circles.memberOf.leave') }}
            </button>
          </div>
        </article>
      </div>
    </template>
  </div>

  <CircleNameDialog
    v-if="creating"
    ref="nameDialog"
    :title="t('circles.form.titleNew')"
    :submit-label="t('circles.form.create')"
    :busy="saving"
    @close="creating = false"
    @submit="create"
  />

  <ConfirmDialog
    v-if="leaving"
    :title="t('circles.memberOf.leaveTitle', { name: leaving.name })"
    :text="t('circles.memberOf.leaveText', { name: leaving.owner.displayName })"
    :confirm-label="t('circles.memberOf.leaveConfirm')"
    :busy="saving"
    @close="leaving = null"
    @confirm="confirmLeave"
  />
</template>
