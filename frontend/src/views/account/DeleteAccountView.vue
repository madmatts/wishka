<script setup lang="ts">
import { Bell, Gift, List, TriangleAlert, Users } from '@lucide/vue'
import { computed, onMounted, reactive, ref, useTemplateRef, watch, nextTick } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'

import { authApi } from '@/api/auth'
import { circlesApi } from '@/api/circles'
import { itemsApi } from '@/api/items'
import { reservationsApi } from '@/api/reservations'
import { wishlistsApi } from '@/api/wishlists'
import FormAlert from '@/components/ui/FormAlert.vue'
import GoogleButton from '@/components/ui/GoogleButton.vue'
import PasswordField from '@/components/ui/PasswordField.vue'
import TextField from '@/components/ui/TextField.vue'
import { useClearUserData } from '@/composables/useClearUserData'
import { useFormErrors } from '@/composables/useFormErrors'
import { useAuthStore } from '@/stores/auth'
import { usePushStore } from '@/stores/push'

type Step = 'explain' | 'reauth' | 'confirm'

/** Design P8-delete-*: what happens, prove it's you, type the word. Google login comes back to the last step. */
const AFTER_GOOGLE = '/profile/delete?step=confirm'

const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const push = usePushStore()
const clearUserData = useClearUserData()
const { fieldErrors, formError, setField, reset, applyApiError } = useFormErrors([
  'password',
] as const)

const step = ref<Step>(route.query.step === 'confirm' ? 'confirm' : 'explain')
const heading = useTemplateRef<HTMLElement>('heading')
const counts = reactive<Record<'items' | 'lists' | 'circles' | 'reservations', number | null>>({
  items: null,
  lists: null,
  circles: null,
  reservations: null,
})
const password = ref('')
const typed = ref('')
const typedChecked = ref(false)
const busy = ref(false)

const user = computed(() => auth.user)
const google = computed(() => user.value?.linkedLogins.find((login) => login.provider === 'GOOGLE'))
const word = computed(() => t('account.delete.confirm.word'))
const typedRight = computed(() => typed.value.trim() === word.value)
const typedError = computed(() =>
  typedChecked.value && typed.value !== '' && !typedRight.value
    ? t('account.delete.confirm.wrong', { word: word.value })
    : undefined,
)

const parts = computed(() => [
  { key: 'items', icon: Gift, caption: caption('items') },
  { key: 'lists', icon: List, caption: caption('lists') },
  { key: 'circles', icon: Users, caption: caption('circles') },
  { key: 'notifications', icon: Bell, caption: t('account.delete.explain.mentions') },
])

function caption(part: 'items' | 'lists' | 'circles'): string {
  const count = counts[part]
  return count ? t(`account.delete.explain.${part}Count`, { count }, count) : ''
}

/** Only informative: a number that can't be loaded is left out. */
onMounted(async () => {
  const load = async (part: keyof typeof counts, count: () => Promise<number>) => {
    counts[part] = await count().catch(() => null)
  }
  await Promise.all([
    load('items', async () => {
      const { activeCount, archiveCount } = await itemsApi.list()
      return activeCount + archiveCount
    }),
    load('lists', async () => (await wishlistsApi.list()).wishlists.length),
    load('circles', async () => (await circlesApi.list()).circles.length),
    load('reservations', async () => (await reservationsApi.list()).activeCount),
  ])
})

/** A new step replaces the page: screen readers and keyboard users start at its heading. */
watch(step, async () => {
  await nextTick()
  heading.value?.focus()
})

async function reauthenticate(): Promise<void> {
  reset()
  if (!password.value) {
    setField('password', 'auth.validation.passwordRequired')
    return
  }
  busy.value = true
  try {
    await authApi.reauthenticate(password.value)
    password.value = ''
    step.value = 'confirm'
  } catch (error) {
    if (applyApiError(error) === 'CURRENT_PASSWORD_INVALID') {
      formError.value = null
      setField('password', 'account.delete.reauth.wrong')
    }
  } finally {
    busy.value = false
  }
}

async function deleteAccount(): Promise<void> {
  typedChecked.value = true
  if (!typedRight.value || busy.value) {
    return
  }
  reset()
  busy.value = true
  try {
    await auth.deleteAccount()
  } catch (error) {
    if (applyApiError(error) === 'REAUTHENTICATION_REQUIRED') {
      step.value = 'reauth'
    }
    busy.value = false
    return
  }
  // The server has already forgotten this browser; this ends the subscription in the browser itself.
  await push.disable().catch(() => undefined)
  clearUserData()
  await router.replace({ name: 'account-deleted' })
}
</script>

<template>
  <div v-if="user" class="flex max-w-215 flex-col gap-6 pb-8">
    <template v-if="step === 'explain'">
      <div class="flex flex-col gap-2">
        <h2 ref="heading" class="t-h2" tabindex="-1">{{ t('account.delete.explain.title') }}</h2>
        <p class="t-body text-text-muted">{{ t('account.delete.explain.lead') }}</p>
      </div>
      <section class="section-card" aria-labelledby="delete-forever">
        <h3 id="delete-forever" class="t-h3">{{ t('account.delete.explain.forever') }}</h3>
        <ul class="rows m-0 list-none p-0">
          <li v-for="part in parts" :key="part.key" class="row-item">
            <span class="lead bg-danger-50! text-danger-700!"
              ><component :is="part.icon" class="icon" aria-hidden="true"
            /></span>
            <span class="flex flex-col">
              <span class="t-label">{{ t(`account.delete.explain.${part.key}`) }}</span>
              <span v-if="part.caption" class="t-caption">{{ part.caption }}</span>
            </span>
          </li>
        </ul>
      </section>
      <section
        v-if="counts.reservations"
        class="section-card"
        aria-labelledby="delete-reservations"
        data-testid="reservations-stay"
      >
        <h3 id="delete-reservations" class="t-h3">{{ t('account.delete.reservations.title') }}</h3>
        <i18n-t keypath="account.delete.reservations.text" tag="p" class="t-body" scope="global">
          <template #count>{{ counts.reservations }}</template>
          <template #link>
            <RouterLink :to="{ name: 'reservations' }" class="underline">{{
              t('account.delete.reservations.link')
            }}</RouterLink>
          </template>
        </i18n-t>
      </section>
      <div class="flex flex-col-reverse gap-2 lg:flex-row lg:justify-end">
        <RouterLink :to="{ name: 'profile' }" class="btn btn-ghost btn-lg">
          {{ t('account.delete.cancel') }}
        </RouterLink>
        <button
          type="button"
          class="btn btn-primary btn-lg"
          data-testid="to-reauth"
          @click="step = 'reauth'"
        >
          {{ t('account.delete.next') }}
        </button>
      </div>
    </template>

    <form
      v-else-if="step === 'reauth'"
      class="flex max-w-120 flex-col gap-5"
      novalidate
      @submit.prevent="reauthenticate"
    >
      <div class="flex flex-col gap-2">
        <h2 ref="heading" class="t-h2" tabindex="-1">{{ t('account.delete.reauth.title') }}</h2>
        <p class="t-body text-text-muted">
          {{
            user.hasPassword
              ? t('account.delete.reauth.password', { email: user.email })
              : t('account.delete.reauth.google', { email: google?.email ?? user.email })
          }}
        </p>
      </div>
      <FormAlert
        v-if="formError"
        :title="
          formError === 'REAUTHENTICATION_REQUIRED'
            ? t('account.delete.reauth.expired')
            : t(`errors.${formError}`)
        "
      />
      <PasswordField
        v-if="user.hasPassword"
        id="delete-password"
        v-model="password"
        autocomplete="current-password"
        :label="t('auth.fields.password')"
        :error="fieldErrors.password && t(fieldErrors.password)"
      />
      <button
        v-if="user.hasPassword"
        type="submit"
        class="btn btn-primary btn-lg btn-block"
        :disabled="busy"
      >
        <span v-if="busy" class="spinner" aria-hidden="true"></span>{{ t('account.delete.next') }}
      </button>
      <template v-if="google">
        <div
          v-if="user.hasPassword"
          class="flex items-center gap-3 text-sm text-text-muted"
          role="separator"
        >
          <span class="h-px flex-1 bg-border"></span>{{ t('account.delete.reauth.or')
          }}<span class="h-px flex-1 bg-border"></span>
        </div>
        <GoogleButton :return-to="AFTER_GOOGLE" :label="t('account.delete.reauth.googleButton')" />
      </template>
      <RouterLink :to="{ name: 'profile' }" class="btn btn-ghost btn-block">
        {{ t('account.delete.cancel') }}
      </RouterLink>
    </form>

    <form v-else class="flex max-w-120 flex-col gap-5" novalidate @submit.prevent="deleteAccount">
      <div class="flex flex-col gap-2">
        <h2 ref="heading" class="t-h2" tabindex="-1">{{ t('account.delete.confirm.title') }}</h2>
        <i18n-t
          keypath="account.delete.confirm.text"
          tag="p"
          class="t-body text-text-muted"
          scope="global"
        >
          <template #word>
            <strong class="text-text">{{ word }}</strong>
          </template>
        </i18n-t>
      </div>
      <FormAlert v-if="formError" :title="t(`errors.${formError}`)" />
      <div @focusout="typedChecked = true">
        <TextField
          id="delete-word"
          v-model="typed"
          autocomplete="off"
          :label="t('account.delete.confirm.label', { word })"
          :error="typedError"
        />
      </div>
      <div class="banner banner-danger">
        <TriangleAlert class="icon" aria-hidden="true" />
        <p>{{ t('account.delete.confirm.warning') }}</p>
      </div>
      <button
        type="submit"
        class="btn btn-danger btn-lg btn-block"
        :disabled="!typedRight || busy"
        data-testid="delete-account"
      >
        <span v-if="busy" class="spinner" aria-hidden="true"></span
        >{{ t('account.delete.confirm.submit') }}
      </button>
      <RouterLink :to="{ name: 'profile' }" class="btn btn-ghost btn-block">
        {{ t('account.delete.cancel') }}
      </RouterLink>
    </form>
  </div>
</template>
