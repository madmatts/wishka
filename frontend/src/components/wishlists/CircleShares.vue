<script setup lang="ts">
import { Plus, RefreshCw, Users } from '@lucide/vue'
import { onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'

import { wishlistsApi } from '@/api/wishlists'
import { useApiErrorToast } from '@/composables/useApiErrorToast'
import type { CircleShare, SharedCircle } from '@/types/api'

/** "Share with circles" (design P5 share-circles): one switch per circle, saved at once. */
const props = defineProps<{ wishlistId: number }>()
const emit = defineEmits<{ changed: [sharedWith: SharedCircle[]] }>()

const { t } = useI18n()
const { showError } = useApiErrorToast()

const circles = ref<CircleShare[] | null>(null)
const failed = ref(false)
const saving = ref(false)

async function load(): Promise<void> {
  failed.value = false
  try {
    circles.value = (await wishlistsApi.shares(props.wishlistId)).circles
  } catch {
    failed.value = true
  }
}
onMounted(load)

async function toggle(circle: CircleShare, event: Event): Promise<void> {
  const input = event.target as HTMLInputElement
  const wanted = (circles.value ?? [])
    .filter((other) => (other.id === circle.id ? input.checked : other.shared))
    .map((other) => other.id)
  saving.value = true
  try {
    circles.value = (await wishlistsApi.setShares(props.wishlistId, wanted)).circles
    emit(
      'changed',
      circles.value.filter((other) => other.shared).map(({ id, name }) => ({ id, name })),
    )
  } catch (error) {
    input.checked = circle.shared // back to what is saved
    showError(error)
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <section
    v-if="circles?.length === 0"
    class="bg-surface-sunken flex flex-col items-start gap-2 rounded-md p-3.5"
    data-testid="share-no-circles"
  >
    <h3 class="t-label">{{ t('lists.share.circles') }}</h3>
    <p class="t-caption">{{ t('lists.share.noCirclesText') }}</p>
    <RouterLink :to="{ name: 'circles' }" class="btn btn-secondary">
      <Plus class="icon" aria-hidden="true" />{{ t('lists.share.newCircle') }}
    </RouterLink>
  </section>

  <section v-else class="flex flex-col gap-1" :aria-busy="!circles && !failed">
    <h3 class="t-label flex items-center gap-2">
      <Users class="icon" aria-hidden="true" />{{ t('lists.share.circles') }}
    </h3>
    <template v-if="circles">
      <div class="rows">
        <label
          v-for="circle in circles"
          :key="circle.id"
          class="row-item cursor-pointer"
          data-testid="share-circle"
        >
          <span class="lead"><Users class="icon" aria-hidden="true" /></span>
          <span class="flex min-w-0 flex-1 flex-col">
            <span class="t-label truncate text-base">{{ circle.name }}</span>
            <span class="t-caption">
              {{ t('circles.overview.people', { count: circle.memberCount }, circle.memberCount) }}
            </span>
          </span>
          <input
            type="checkbox"
            role="switch"
            class="switch"
            :checked="circle.shared"
            :disabled="saving"
            :aria-label="t('lists.share.withCircle', { name: circle.name })"
            @change="toggle(circle, $event)"
          />
        </label>
      </div>
      <p class="t-caption">{{ t('lists.share.circlesHint') }}</p>
    </template>
    <button v-else-if="failed" type="button" class="btn btn-secondary self-start" @click="load">
      <RefreshCw class="icon" aria-hidden="true" />{{ t('lists.overview.retry') }}
    </button>
    <div v-else class="skeleton h-14 w-full"></div>
  </section>
</template>
