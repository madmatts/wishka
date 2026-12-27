<script setup lang="ts">
import { BadgeCheck, Ban, CircleCheck, Clock, Link2Off, MailCheck, Users } from '@lucide/vue'
import { storeToRefs } from 'pinia'
import { computed, onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'

import { authApi } from '@/api/auth'
import { invitationsApi, myInvitation, type InvitationAccess } from '@/api/circles'
import { ApiError } from '@/api/problem'
import AuthLayout from '@/components/layout/AuthLayout.vue'
import ResultPanel from '@/components/ui/ResultPanel.vue'
import UserAvatar from '@/components/ui/UserAvatar.vue'
import { useApiErrorToast } from '@/composables/useApiErrorToast'
import { useAuthStore } from '@/stores/auth'
import { useToastStore } from '@/stores/toast'
import type { AcceptedInvitation, InvitationView } from '@/types/api'

/**
 * The invitation link from the email (design P4 invite page). Anyone holding the link may join with whatever account
 * they use (D-3). Only a confirmed email makes a member (D-45): an unconfirmed account that joins holds the invitation
 * and becomes a member automatically after confirming. Logged-out visitors see only a masked address and register
 * (back here after verifying) or log in.
 */
const props = defineProps<{
  /** From the emailed link… */
  token?: string
  /** …or the invitation's id, opened from a notification. */
  id?: number
}>()

const { t } = useI18n()
const auth = useAuthStore()
const { user, isAuthenticated } = storeToRefs(auth)
const toast = useToastStore()
const { showError } = useApiErrorToast()

type Outcome = 'accepted' | 'declined' | 'invalid' | 'expired' | 'used'

const invitation = ref<InvitationView | null>(null)
const outcome = ref<Outcome | null>(null)
const accepted = ref<AcceptedInvitation | null>(null)
const busy = ref(false)
const loading = ref(true)

const access = computed<InvitationAccess>(() => {
  const { id, token = '' } = props
  return id !== undefined
    ? myInvitation(id)
    : {
        view: () => invitationsApi.view(token),
        accept: () => invitationsApi.accept(token),
        decline: () => invitationsApi.decline(token),
      }
})
/** Where registration and login bring a visitor back to; only the emailed link works logged out. */
const here = computed(() => `/invite/${props.token}`)

async function load(): Promise<void> {
  loading.value = true
  try {
    invitation.value = await access.value.view()
    if (invitation.value.status === 'EXPIRED') {
      outcome.value = 'expired'
    } else if (invitation.value.status !== 'PENDING') {
      outcome.value = 'used'
    }
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) {
      outcome.value = 'invalid'
    } else {
      showError(error)
    }
  } finally {
    loading.value = false
  }
}
onMounted(load)

/** What the page shows for a still-valid invitation. */
const state = computed(() => {
  const view = invitation.value
  if (!view || outcome.value) {
    return null
  }
  if (!isAuthenticated.value || !view.viewer) {
    return 'loggedOut'
  }
  if (view.viewer.ownCircle) {
    return 'own'
  }
  if (view.viewer.alreadyMember) {
    return 'member'
  }
  if (view.viewer.claimedByYou) {
    return 'claimed'
  }
  return user.value?.emailVerified ? 'ready' : 'unverified'
})

async function accept(): Promise<void> {
  busy.value = true
  try {
    const result = await access.value.accept()
    if (result.pendingVerification && invitation.value?.viewer) {
      invitation.value = {
        ...invitation.value,
        viewer: { ...invitation.value.viewer, claimedByYou: true },
      }
    } else {
      accepted.value = result
      outcome.value = 'accepted'
    }
  } catch (error) {
    handleAnswerError(error)
  } finally {
    busy.value = false
  }
}

async function decline(): Promise<void> {
  busy.value = true
  try {
    await access.value.decline()
    outcome.value = 'declined'
  } catch (error) {
    handleAnswerError(error)
  } finally {
    busy.value = false
  }
}

function handleAnswerError(error: unknown): void {
  if (error instanceof ApiError) {
    if (error.code === 'INVITATION_EXPIRED') {
      outcome.value = 'expired'
      return
    }
    if (error.code === 'INVITATION_USED') {
      outcome.value = 'used'
      return
    }
    if (error.code === 'INVITATION_INVALID') {
      outcome.value = 'invalid'
      return
    }
  }
  showError(error)
}

async function resendVerification(): Promise<void> {
  busy.value = true
  try {
    await authApi.resendVerification()
    toast.show('info', 'auth.verify.resent', { email: user.value?.email })
  } catch (error) {
    showError(error)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <AuthLayout>
    <p v-if="loading" class="flex items-center gap-3" role="status">
      <span class="spinner text-primary" aria-hidden="true"></span>{{ t('common.loading') }}
    </p>

    <ResultPanel
      v-else-if="outcome === 'accepted' && accepted"
      :icon="CircleCheck"
      tone="success"
      :title="t('invitations.accepted.title', { name: accepted.circleName })"
    >
      <p class="t-body-lg text-text-muted max-w-80">
        {{ t('invitations.accepted.text', { name: accepted.ownerName }) }}
      </p>
      <template #actions>
        <RouterLink :to="{ name: 'shared' }" class="btn btn-primary btn-lg btn-block">
          {{ t('invitations.accepted.seeLists', { name: accepted.ownerName }) }}
        </RouterLink>
      </template>
    </ResultPanel>

    <ResultPanel
      v-else-if="outcome === 'declined'"
      :icon="Ban"
      tone="info"
      :title="t('invitations.declined.title')"
    >
      <p class="t-body-lg text-text-muted">{{ t('invitations.declined.text') }}</p>
      <template #actions>
        <RouterLink :to="{ name: 'items' }" class="btn btn-primary btn-lg btn-block">
          {{ t('invitations.goToApp') }}
        </RouterLink>
      </template>
    </ResultPanel>

    <ResultPanel
      v-else-if="outcome === 'expired'"
      :icon="Clock"
      tone="warning"
      :title="t('invitations.expired.title')"
    >
      <p class="t-body-lg text-text-muted">
        {{
          invitation
            ? t('invitations.expired.text', { name: invitation.inviterName })
            : t('invitations.expired.textNoName')
        }}
      </p>
      <template #actions>
        <RouterLink :to="{ name: 'home' }" class="btn btn-primary btn-lg btn-block">
          {{ t('invitations.goToApp') }}
        </RouterLink>
      </template>
    </ResultPanel>

    <ResultPanel
      v-else-if="outcome === 'used'"
      :icon="BadgeCheck"
      tone="info"
      :title="t('invitations.used.title')"
    >
      <p class="t-body-lg text-text-muted">{{ t('invitations.used.text') }}</p>
      <template #actions>
        <RouterLink
          v-if="isAuthenticated"
          :to="{ name: 'circles', query: { tab: 'member' } }"
          class="btn btn-primary btn-lg btn-block"
        >
          {{ t('invitations.used.toCircles') }}
        </RouterLink>
        <RouterLink
          v-else
          :to="{ name: 'login', query: { redirect: '/circles?tab=member' } }"
          class="btn btn-primary btn-lg btn-block"
        >
          {{ t('auth.login.submit') }}
        </RouterLink>
      </template>
    </ResultPanel>

    <ResultPanel
      v-else-if="outcome === 'invalid' || !invitation"
      :icon="Link2Off"
      tone="warning"
      :title="t('invitations.invalid.title')"
    >
      <p class="t-body-lg text-text-muted">{{ t('invitations.invalid.text') }}</p>
      <template #actions>
        <RouterLink :to="{ name: 'home' }" class="btn btn-primary btn-lg btn-block">
          {{ t('invitations.goToApp') }}
        </RouterLink>
      </template>
    </ResultPanel>

    <ResultPanel
      v-else-if="state === 'own'"
      :icon="Users"
      tone="info"
      :title="t('invitations.own.title')"
    >
      <p class="t-body-lg text-text-muted">{{ t('invitations.own.text') }}</p>
      <template #actions>
        <RouterLink :to="{ name: 'circles' }" class="btn btn-primary btn-lg btn-block">
          {{ t('invitations.own.toCircle', { name: invitation.circleName }) }}
        </RouterLink>
      </template>
    </ResultPanel>

    <ResultPanel
      v-else-if="state === 'member'"
      :icon="CircleCheck"
      tone="success"
      :title="t('invitations.member.title', { name: invitation.circleName })"
    >
      <template #actions>
        <RouterLink
          :to="{ name: 'circles', query: { tab: 'member' } }"
          class="btn btn-primary btn-lg btn-block"
        >
          {{ t('invitations.used.toCircles') }}
        </RouterLink>
      </template>
    </ResultPanel>

    <ResultPanel
      v-else-if="state === 'claimed' && user"
      :icon="MailCheck"
      tone="info"
      :title="t('invitations.claimed.title')"
      data-testid="invite-claimed"
    >
      <p class="t-body-lg text-text-muted max-w-80">
        {{ t('invitations.claimed.text', { circle: invitation.circleName, email: user.email }) }}
      </p>
      <template #actions>
        <button
          type="button"
          class="btn btn-primary btn-lg btn-block"
          :disabled="busy"
          @click="resendVerification"
        >
          {{ t('auth.verify.sendNewLink') }}
        </button>
        <button
          type="button"
          class="btn btn-ghost btn-block"
          :disabled="busy"
          data-testid="invite-decline"
          @click="decline"
        >
          {{ t('invitations.claimed.decline') }}
        </button>
      </template>
    </ResultPanel>

    <!-- A valid invitation: logged out, logged in (verified or not) -->
    <section v-else class="flex flex-col gap-5" data-testid="invitation">
      <div class="flex flex-col items-center gap-3 text-center">
        <div class="flex" aria-hidden="true">
          <UserAvatar :name="invitation.inviterName" size="lg" />
          <span class="avatar avatar-lg bg-primary-600 -ml-3 text-white">
            <Users class="icon" />
          </span>
        </div>
        <h1 class="t-h1">
          {{
            t('invitations.title', { name: invitation.inviterName, circle: invitation.circleName })
          }}
        </h1>
        <p class="t-body text-text-muted">
          {{ t('invitations.text', { name: invitation.inviterName }) }}
        </p>
      </div>

      <template v-if="state === 'loggedOut'">
        <div class="flex flex-col gap-2">
          <RouterLink
            :to="{ name: 'register', query: { redirect: here } }"
            class="btn btn-primary btn-lg btn-block"
            data-testid="invite-register"
          >
            {{ t('invitations.register') }}
          </RouterLink>
          <RouterLink
            :to="{ name: 'login', query: { redirect: here } }"
            class="btn btn-secondary btn-lg btn-block"
          >
            {{ t('invitations.login') }}
          </RouterLink>
        </div>
        <p class="t-caption text-center">
          {{ t('invitations.sentTo', { email: invitation.invitedEmailHint }) }}
        </p>
      </template>

      <template v-else-if="user">
        <div class="card flex items-center gap-3 p-3">
          <UserAvatar :name="user.displayName" />
          <span class="flex min-w-0 flex-col">
            <span class="t-label">{{ t('invitations.joinAs', { name: user.displayName }) }}</span>
            <span class="t-caption truncate">{{ user.email }}</span>
          </span>
        </div>

        <div
          v-if="state === 'unverified'"
          class="banner banner-warning"
          data-testid="invite-unverified"
        >
          <MailCheck class="icon" aria-hidden="true" />
          <div class="flex-1">
            <strong>{{ t('invitations.unverified.title') }}</strong>
            <p>{{ t('invitations.unverified.text', { email: user.email }) }}</p>
            <div class="actions">
              <button
                type="button"
                class="btn btn-secondary"
                :disabled="busy"
                @click="resendVerification"
              >
                {{ t('auth.verify.sendNewLink') }}
              </button>
            </div>
          </div>
        </div>

        <div class="flex flex-col gap-2">
          <button
            type="button"
            class="btn btn-primary btn-lg btn-block"
            :disabled="busy"
            data-testid="invite-accept"
            @click="accept"
          >
            {{ t('invitations.accept') }}
          </button>
          <button
            type="button"
            class="btn btn-ghost btn-block"
            :disabled="busy"
            data-testid="invite-decline"
            @click="decline"
          >
            {{ t('invitations.decline') }}
          </button>
        </div>
        <p
          v-if="invitation.invitedEmail && invitation.invitedEmail !== user.email.toLowerCase()"
          class="t-caption text-center"
        >
          {{ t('invitations.sentTo', { email: invitation.invitedEmail }) }}
        </p>
      </template>
    </section>
  </AuthLayout>
</template>
