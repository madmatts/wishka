<script setup lang="ts">
import {
  Clock,
  EllipsisVertical,
  Mail,
  Pencil,
  RefreshCw,
  Trash2,
  TriangleAlert,
  UserMinus,
  UserPlus,
  Users,
} from '@lucide/vue'
import { computed, onBeforeUnmount, ref, useTemplateRef, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'

import { circlesApi } from '@/api/circles'
import { ApiError } from '@/api/problem'
import CircleNameDialog from '@/components/circles/CircleNameDialog.vue'
import InviteDialog from '@/components/circles/InviteDialog.vue'
import ConfirmDialog from '@/components/profile/ConfirmDialog.vue'
import UserAvatar from '@/components/ui/UserAvatar.vue'
import { useApiErrorToast } from '@/composables/useApiErrorToast'
import { DESKTOP_QUERY, useMediaQuery } from '@/composables/useMediaQuery'
import { usePageStore } from '@/stores/page'
import { useToastStore } from '@/stores/toast'
import type { OwnerCircleDetail, OwnerInvitation, OwnerMember } from '@/types/api'

/**
 * One of my circles (design P4 circle detail): members ("invited x, joined as y", D-3), pending and expired
 * invitations (resend, revoke), invite, rename, delete. Removing a member and deleting the circle are silent (D-4).
 */
const props = defineProps<{ id: number }>()

const { t, d } = useI18n()
const router = useRouter()
const toast = useToastStore()
const page = usePageStore()
const { showError } = useApiErrorToast()
const isDesktop = useMediaQuery(DESKTOP_QUERY)

const circle = ref<OwnerCircleDetail | null>(null)
const failed = ref(false)
const busy = ref(false)
const inviting = ref(false)
const renaming = ref(false)
const deleting = ref(false)
const menuOpen = ref(false)
const removing = ref<OwnerMember | null>(null)
const inviteDialog = useTemplateRef<InstanceType<typeof InviteDialog>>('inviteDialog')
const nameDialog = useTemplateRef<InstanceType<typeof CircleNameDialog>>('nameDialog')

async function load(): Promise<void> {
  failed.value = false
  try {
    circle.value = await circlesApi.get(props.id)
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) {
      showError(error)
      await router.replace({ name: 'circles' })
      return
    }
    failed.value = true
  }
}
watch(() => props.id, load, { immediate: true })
watch(circle, (current) => page.setTitle(current?.name ?? null), { immediate: true })
onBeforeUnmount(() => page.setTitle(null))

const summary = computed(() => {
  if (!circle.value) {
    return ''
  }
  const members = circle.value.members.length
  const invitations = circle.value.invitations.filter((i) => i.status === 'PENDING').length
  const parts = [t('circles.detail.members', { count: members }, members)]
  if (invitations > 0) {
    parts.push(t('circles.detail.invitations', { count: invitations }, invitations))
  }
  return parts.join(' · ')
})

/** "wygasa za 5 dni" / "wygasa dziś" for a pending invitation. */
function expiresIn(invitation: OwnerInvitation): string {
  const days = Math.ceil((new Date(invitation.expiresAt).getTime() - Date.now()) / 86_400_000)
  return days <= 1
    ? t('circles.detail.expiresToday')
    : t('circles.detail.expiresIn', { count: days }, days)
}

async function run(action: () => Promise<OwnerCircleDetail>): Promise<boolean> {
  busy.value = true
  try {
    circle.value = await action()
    return true
  } catch (error) {
    showError(error)
    return false
  } finally {
    busy.value = false
  }
}

async function invite(emails: string[]): Promise<void> {
  busy.value = true
  try {
    circle.value = await circlesApi.invite(props.id, emails)
    inviting.value = false
    toast.show('success', 'circles.invite.sent', { count: emails.length })
  } catch (error) {
    if (
      error instanceof ApiError &&
      (error.code === 'ALREADY_MEMBER' || error.code === 'CANNOT_JOIN_OWN_CIRCLE')
    ) {
      inviteDialog.value?.setError(t(`circles.invite.refused.${error.code}`, error.params))
    } else {
      showError(error)
    }
  } finally {
    busy.value = false
  }
}

async function resend(invitation: OwnerInvitation): Promise<void> {
  if (await run(() => circlesApi.resendInvitation(props.id, invitation.id))) {
    toast.show('success', 'circles.detail.resent', { email: invitation.email })
  }
}

async function revoke(invitation: OwnerInvitation): Promise<void> {
  if (await run(() => circlesApi.revokeInvitation(props.id, invitation.id))) {
    toast.show('success', 'circles.detail.revoked', { email: invitation.email })
  }
}

async function rename(name: string): Promise<void> {
  busy.value = true
  try {
    circle.value = await circlesApi.rename(props.id, name)
    renaming.value = false
    toast.show('success', 'circles.toast.renamed')
  } catch (error) {
    if (error instanceof ApiError && error.code === 'VALIDATION_FAILED') {
      nameDialog.value?.setError(t('circles.form.nameRequired'))
    } else {
      showError(error)
    }
  } finally {
    busy.value = false
  }
}

async function confirmRemoveMember(): Promise<void> {
  const member = removing.value
  removing.value = null
  if (member && (await run(() => circlesApi.removeMember(props.id, member.userId)))) {
    toast.show('success', 'circles.removeMember.done', { name: member.displayName })
  }
}

async function confirmDelete(): Promise<void> {
  const name = circle.value?.name ?? ''
  busy.value = true
  try {
    await circlesApi.remove(props.id)
    toast.show('success', 'circles.delete.done', { name })
    await router.replace({ name: 'circles' })
  } catch (error) {
    showError(error)
  } finally {
    busy.value = false
    deleting.value = false
  }
}

function openFromMenu(action: 'rename' | 'delete'): void {
  menuOpen.value = false
  if (action === 'rename') {
    renaming.value = true
  } else {
    deleting.value = true
  }
}
</script>

<template>
  <div v-if="failed" class="banner banner-danger" role="alert">
    <TriangleAlert class="icon" aria-hidden="true" />
    <div class="flex-1">
      <strong>{{ t('circles.detail.errorTitle') }}</strong>
      <p>{{ t('lists.overview.errorText') }}</p>
      <div class="actions">
        <button type="button" class="btn btn-secondary" @click="load">
          <RefreshCw class="icon" aria-hidden="true" />{{ t('lists.overview.retry') }}
        </button>
      </div>
    </div>
  </div>

  <div v-else-if="!circle" class="flex flex-col gap-3" aria-busy="true">
    <span class="sr-only" role="status">{{ t('common.loading') }}</span>
    <div class="skeleton h-5.5 w-[55%] rounded-full"></div>
    <div v-for="n in 3" :key="n" class="skeleton h-16 w-full"></div>
  </div>

  <template v-else>
    <Teleport defer to="#page-actions">
      <template v-if="isDesktop">
        <button type="button" class="btn btn-primary" @click="inviting = true">
          <UserPlus class="icon" aria-hidden="true" />{{ t('circles.detail.invite') }}
        </button>
        <button type="button" class="btn btn-secondary" @click="renaming = true">
          <Pencil class="icon" aria-hidden="true" />{{ t('circles.detail.rename') }}
        </button>
        <button type="button" class="btn btn-ghost text-danger-700" @click="deleting = true">
          <Trash2 class="icon" aria-hidden="true" />{{ t('circles.detail.delete') }}
        </button>
      </template>
      <div v-else class="relative">
        <button
          type="button"
          class="btn btn-ghost btn-icon"
          :aria-label="t('circles.detail.options')"
          aria-haspopup="menu"
          :aria-expanded="menuOpen"
          @click="menuOpen = !menuOpen"
        >
          <EllipsisVertical class="icon" aria-hidden="true" />
        </button>
        <div v-if="menuOpen" class="menu absolute top-full right-0 z-30 w-56" role="menu">
          <button type="button" class="menu-item" role="menuitem" @click="openFromMenu('rename')">
            <Pencil class="icon" aria-hidden="true" />{{ t('circles.detail.rename') }}
          </button>
          <button
            type="button"
            class="menu-item text-danger-700"
            role="menuitem"
            @click="openFromMenu('delete')"
          >
            <Trash2 class="icon" aria-hidden="true" />{{ t('circles.detail.delete') }}
          </button>
        </div>
      </div>
    </Teleport>

    <div class="flex flex-col gap-5 lg:max-w-200">
      <div class="flex items-center gap-3">
        <span class="thumb size-13 bg-primary-50 text-primary-700" aria-hidden="true">
          <Users class="icon" />
        </span>
        <span class="t-caption" data-testid="circle-summary">{{ summary }}</span>
      </div>

      <div
        v-if="circle.members.length === 0 && circle.invitations.length === 0"
        class="empty"
        data-testid="circle-empty"
      >
        <div class="empty-art bg-primary-50 text-primary-700" aria-hidden="true">
          <UserPlus class="icon icon-xl" />
        </div>
        <h2 class="t-h2">{{ t('circles.detail.emptyTitle') }}</h2>
        <p class="t-body text-text-muted max-w-80">{{ t('circles.detail.emptyText') }}</p>
        <button
          type="button"
          class="btn btn-primary btn-lg btn-block lg:w-auto"
          @click="inviting = true"
        >
          <UserPlus class="icon" aria-hidden="true" />{{ t('circles.detail.invite') }}
        </button>
      </div>

      <template v-else>
        <button
          v-if="!isDesktop"
          type="button"
          class="btn btn-primary btn-lg btn-block"
          @click="inviting = true"
        >
          <UserPlus class="icon" aria-hidden="true" />{{ t('circles.detail.invite') }}
        </button>

        <section v-if="circle.members.length > 0" class="flex flex-col gap-1">
          <h2 class="t-h3">
            {{ t('circles.detail.membersTitle') }}
            <span class="hidden lg:inline">({{ circle.members.length }})</span>
          </h2>
          <ul class="rows m-0 list-none p-0">
            <li
              v-for="(member, index) in circle.members"
              :key="member.userId"
              class="row-item"
              data-testid="member-row"
            >
              <UserAvatar :name="member.displayName" :class="{ 'avatar-alt': index % 2 === 1 }" />
              <span class="flex min-w-0 flex-1 flex-col">
                <span class="t-label text-base">{{ member.displayName }}</span>
                <span class="t-caption truncate">{{ member.email }}</span>
                <span v-if="member.invitedEmail" class="t-caption text-xs" data-testid="joined-as">
                  {{
                    t('circles.detail.joinedAs', {
                      invited: member.invitedEmail,
                      name: member.displayName,
                      email: member.email,
                    })
                  }}
                </span>
              </span>
              <button
                type="button"
                class="btn btn-ghost btn-icon"
                :aria-label="t('circles.removeMember.action', { name: member.displayName })"
                @click="removing = member"
              >
                <UserMinus class="icon" aria-hidden="true" />
              </button>
            </li>
          </ul>
        </section>

        <section v-if="circle.invitations.length > 0" class="flex flex-col gap-1">
          <h2 class="t-h3">
            {{ t('circles.detail.pendingTitle') }}
            <span class="hidden lg:inline">({{ circle.invitations.length }})</span>
          </h2>
          <ul class="rows m-0 list-none p-0">
            <li
              v-for="invitation in circle.invitations"
              :key="invitation.id"
              class="row-item flex-wrap"
              data-testid="invitation-row"
            >
              <span class="avatar bg-neutral-100 text-neutral-600" aria-hidden="true">
                <Mail class="icon icon-sm" />
              </span>
              <span class="flex min-w-0 flex-1 flex-col items-start gap-1">
                <span class="t-label truncate text-base">{{ invitation.email }}</span>
                <span v-if="invitation.status === 'EXPIRED'" class="badge badge-danger">
                  <Clock class="icon icon-sm" aria-hidden="true" />{{ t('circles.detail.expired') }}
                </span>
                <span
                  v-else
                  class="badge badge-warning"
                  :title="d(new Date(invitation.expiresAt), 'long')"
                >
                  <Clock class="icon icon-sm" aria-hidden="true" />{{ expiresIn(invitation) }}
                </span>
                <span
                  v-if="invitation.claimedByName"
                  class="t-caption text-xs"
                  data-testid="invitation-awaiting"
                >
                  {{ t('circles.detail.awaiting', { name: invitation.claimedByName }) }}
                </span>
              </span>
              <div class="flex gap-1">
                <button
                  type="button"
                  class="btn btn-ghost btn-sm min-h-11"
                  :disabled="busy"
                  @click="resend(invitation)"
                >
                  {{ t('circles.detail.resend') }}
                </button>
                <button
                  type="button"
                  class="btn btn-ghost btn-sm text-danger-700 min-h-11"
                  :disabled="busy"
                  @click="revoke(invitation)"
                >
                  {{ t('circles.detail.revoke') }}
                </button>
              </div>
            </li>
          </ul>
        </section>
      </template>
    </div>

    <InviteDialog
      v-if="inviting"
      ref="inviteDialog"
      :circle-name="circle.name"
      :busy="busy"
      @close="inviting = false"
      @submit="invite"
    />
    <CircleNameDialog
      v-if="renaming"
      ref="nameDialog"
      :title="t('circles.form.titleRename')"
      :submit-label="t('circles.form.save')"
      :initial="circle.name"
      :busy="busy"
      @close="renaming = false"
      @submit="rename"
    />
    <ConfirmDialog
      v-if="removing"
      :title="t('circles.removeMember.title', { name: removing.displayName })"
      :text="t('circles.removeMember.text', { name: removing.displayName, circle: circle.name })"
      :confirm-label="t('circles.removeMember.confirm')"
      :busy="busy"
      @close="removing = null"
      @confirm="confirmRemoveMember"
    />
    <ConfirmDialog
      v-if="deleting"
      :title="t('circles.delete.title', { name: circle.name })"
      :text="t('circles.delete.text', { count: circle.members.length }, circle.members.length)"
      :confirm-label="t('circles.delete.confirm')"
      :busy="busy"
      @close="deleting = false"
      @confirm="confirmDelete"
    />
  </template>
</template>
