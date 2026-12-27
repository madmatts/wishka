import { createRouter, createWebHistory, type RouteLocationNormalized } from 'vue-router'

import { ApiError, NETWORK_ERROR } from '@/api/problem'
import AppShell from '@/components/layout/AppShell.vue'
import { loadEarlyAccessConfig } from '@/composables/useEarlyAccessConfig'
import { sharedItemLocation } from '@/pwa/share'
import { useAuthStore } from '@/stores/auth'

declare module 'vue-router' {
  interface RouteMeta {
    /** i18n key of the page title (shell header and document title). */
    titleKey?: string
    /** Only for logged-in users; others are sent to the login page. */
    requiresAuth?: boolean
    /** Only for visitors; logged-in users are sent into the app. */
    guestOnly?: boolean
    /**
     * A sub-page of this route (by name): the shell shows a back button and no bottom navigation on mobile, and a
     * breadcrumb on desktop.
     */
    parent?: string
  }
}

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    {
      // D-39: while early access is on, logged-out visitors land on the sign-up page; everyone else goes into the app
      // (or to the login page, as before).
      path: '/',
      name: 'home',
      component: () => import('@/views/earlyaccess/EarlyAccessView.vue'),
      meta: { titleKey: 'earlyAccess.pageTitle' },
      beforeEnter: async () => {
        if (useAuthStore().isAuthenticated) {
          return { name: 'items' }
        }
        const config = await loadEarlyAccessConfig()
        return config.enabled ? true : { name: 'items' }
      },
    },
    {
      path: '/early',
      name: 'early-access',
      component: () => import('@/views/earlyaccess/EarlyAccessView.vue'),
      meta: { titleKey: 'earlyAccess.pageTitle' },
      beforeEnter: async () => {
        const config = await loadEarlyAccessConfig()
        return config.enabled ? true : { name: 'home' }
      },
    },
    {
      // Links in the early-access emails keep working after the page is switched off.
      path: '/early/confirm',
      name: 'early-access-confirm',
      component: () => import('@/views/earlyaccess/EarlyAccessConfirmView.vue'),
      meta: { titleKey: 'earlyAccess.confirm.pageTitle' },
    },
    {
      path: '/early/unsubscribe',
      name: 'early-access-unsubscribe',
      component: () => import('@/views/earlyaccess/EarlyAccessUnsubscribeView.vue'),
      meta: { titleKey: 'earlyAccess.unsubscribe.pageTitle' },
    },
    {
      path: '/login',
      name: 'login',
      component: () => import('@/views/auth/LoginView.vue'),
      meta: { guestOnly: true, titleKey: 'auth.login.title' },
    },
    {
      path: '/register',
      name: 'register',
      component: () => import('@/views/auth/RegisterView.vue'),
      meta: { guestOnly: true, titleKey: 'auth.register.title' },
    },
    {
      path: '/forgot-password',
      name: 'forgot-password',
      component: () => import('@/views/auth/ForgotPasswordView.vue'),
      meta: { guestOnly: true, titleKey: 'auth.forgot.title' },
    },
    {
      path: '/reset',
      name: 'reset-password',
      component: () => import('@/views/auth/ResetPasswordView.vue'),
      meta: { titleKey: 'auth.reset.title' },
    },
    {
      path: '/verify',
      name: 'verify-email',
      component: () => import('@/views/auth/VerifyEmailView.vue'),
      meta: { titleKey: 'auth.verify.pageTitle' },
    },
    {
      path: '/welcome',
      name: 'check-inbox',
      component: () => import('@/views/auth/CheckInboxView.vue'),
      meta: { requiresAuth: true, titleKey: 'auth.inbox.title' },
    },
    {
      path: '/privacy',
      name: 'privacy',
      component: () => import('@/views/PrivacyView.vue'),
      meta: { titleKey: 'privacy.title' },
    },
    {
      // The circle invitation link from the email (Phase 4). Public: logged-out visitors register or log in here.
      path: '/invite/:token',
      name: 'invitation',
      component: () => import('@/views/invite/InvitationView.vue'),
      props: (route) => ({ token: String(route.params.token) }),
      meta: { titleKey: 'invitations.pageTitle' },
    },
    {
      // The same invitation opened from a notification: only for the invited account, no secret link (Phase 7).
      path: '/invitations/:id(\\d+)',
      name: 'my-invitation',
      component: () => import('@/views/invite/InvitationView.vue'),
      props: (route) => ({ id: Number(route.params.id) }),
      meta: { titleKey: 'invitations.pageTitle', requiresAuth: true },
    },
    {
      // Android's share sheet (manifest share_target).
      path: '/share',
      name: 'share-target',
      redirect: (to) => sharedItemLocation(to.query),
    },
    {
      path: '/offline',
      name: 'offline',
      component: () => import('@/views/pwa/OfflineView.vue'),
      meta: { titleKey: 'pwa.offline.title' },
    },
    {
      // A list's public link (Phase 5). Public and read-only; the logged-in owner goes to their own view.
      path: '/l/:token',
      name: 'public-list',
      component: () => import('@/views/shared/PublicListView.vue'),
      props: (route) => ({ token: String(route.params.token) }),
      meta: { titleKey: 'lists.detail.title' },
    },
    {
      path: '/auth/complete',
      name: 'oauth-complete',
      component: () => import('@/views/auth/OAuthCompleteView.vue'),
    },
    {
      path: '/',
      component: AppShell,
      meta: { requiresAuth: true },
      children: [
        {
          path: 'items',
          name: 'items',
          component: () => import('@/views/items/ItemsView.vue'),
          meta: { titleKey: 'nav.items' },
        },
        {
          path: 'items/new',
          name: 'item-new',
          component: () => import('@/views/items/AddItemView.vue'),
          meta: { titleKey: 'items.add.title', parent: 'items' },
        },
        {
          path: 'items/:id(\\d+)',
          name: 'item',
          component: () => import('@/views/items/ItemDetailView.vue'),
          props: (route) => ({ id: Number(route.params.id) }),
          meta: { titleKey: 'items.detail.title', parent: 'items' },
        },
        {
          path: 'items/:id(\\d+)/edit',
          name: 'item-edit',
          component: () => import('@/views/items/ItemEditView.vue'),
          props: (route) => ({ id: Number(route.params.id) }),
          meta: { titleKey: 'items.edit.title', parent: 'items' },
        },
        {
          path: 'lists',
          name: 'lists',
          component: () => import('@/views/lists/ListsView.vue'),
          meta: { titleKey: 'nav.lists' },
        },
        {
          path: 'lists/new',
          name: 'list-new',
          component: () => import('@/views/lists/ListFormView.vue'),
          meta: { titleKey: 'lists.form.titleNew', parent: 'lists' },
        },
        {
          path: 'lists/:id(\\d+)',
          name: 'list',
          component: () => import('@/views/lists/ListDetailView.vue'),
          props: (route) => ({
            id: Number(route.params.id),
            fromPublicLink: route.query.from === 'link',
          }),
          meta: { titleKey: 'lists.detail.title', parent: 'lists' },
        },
        {
          path: 'lists/:id(\\d+)/edit',
          name: 'list-edit',
          component: () => import('@/views/lists/ListFormView.vue'),
          props: (route) => ({ id: Number(route.params.id) }),
          meta: { titleKey: 'lists.form.titleEdit', parent: 'lists' },
        },
        {
          path: 'circles',
          name: 'circles',
          component: () => import('@/views/circles/CirclesView.vue'),
          meta: { titleKey: 'nav.circles' },
        },
        {
          path: 'circles/:id(\\d+)',
          name: 'circle',
          component: () => import('@/views/circles/CircleDetailView.vue'),
          props: (route) => ({ id: Number(route.params.id) }),
          meta: { titleKey: 'circles.detail.title', parent: 'circles' },
        },
        {
          path: 'shared',
          name: 'shared',
          component: () => import('@/views/shared/SharedListsView.vue'),
          meta: { titleKey: 'nav.shared' },
        },
        {
          path: 'shared/lists/:id(\\d+)',
          name: 'shared-list',
          component: () => import('@/views/shared/SharedListView.vue'),
          props: (route) => ({ id: Number(route.params.id) }),
          meta: { titleKey: 'lists.detail.title', parent: 'shared' },
        },
        {
          path: 'shared/lists/:id(\\d+)/items/:itemId(\\d+)',
          name: 'shared-item',
          component: () => import('@/views/shared/SharedItemView.vue'),
          props: (route) => ({
            id: Number(route.params.id),
            itemId: Number(route.params.itemId),
          }),
          // The back link keeps this route's :id (vue-router fills in missing params).
          meta: { titleKey: 'items.detail.title', parent: 'shared-list' },
        },
        {
          path: 'reservations',
          name: 'reservations',
          component: () => import('@/views/reservations/ReservationsView.vue'),
          meta: { titleKey: 'nav.reservations' },
        },
        {
          path: 'notifications',
          name: 'notifications',
          component: () => import('@/views/notifications/NotificationsView.vue'),
          meta: { titleKey: 'nav.notifications', parent: 'items' },
        },
        {
          path: 'profile/notifications',
          name: 'notification-preferences',
          component: () => import('@/views/notifications/NotificationPreferencesView.vue'),
          meta: { titleKey: 'nav.notifications', parent: 'profile' },
        },
        {
          path: 'install',
          name: 'install-ios',
          component: () => import('@/views/pwa/InstallIosView.vue'),
          meta: { titleKey: 'pwa.ios.pageTitle', parent: 'items' },
        },
        {
          path: 'profile/delete',
          name: 'account-delete',
          component: () => import('@/views/account/DeleteAccountView.vue'),
          meta: { titleKey: 'account.delete.pageTitle', parent: 'profile' },
        },
        {
          path: 'profile',
          name: 'profile',
          component: () => import('@/views/app/ProfileView.vue'),
          meta: { titleKey: 'nav.profile' },
        },
      ],
    },
    {
      path: '/server-error',
      name: 'server-error',
      component: () => import('@/views/ServerErrorView.vue'),
      meta: { titleKey: 'serverError.title' },
    },
    {
      path: '/account-deleted',
      name: 'account-deleted',
      component: () => import('@/views/account/AccountDeletedView.vue'),
      meta: { titleKey: 'account.deleted.title' },
    },
    {
      path: '/:pathMatch(.*)*',
      name: 'not-found',
      component: () => import('@/views/NotFoundView.vue'),
      meta: { titleKey: 'notFound.title' },
    },
  ],
})

/** Where to send a visitor after login: only same-app paths, never an absolute URL (open redirect). */
export function safeRedirect(value: unknown): string | undefined {
  return typeof value === 'string' && value.startsWith('/') && !value.startsWith('//')
    ? value
    : undefined
}

/** Where a verification link may bring the user back to: an invitation or a public list (backend: RETURN_PATH). */
export function verificationReturnPath(value: unknown): string | undefined {
  return typeof value === 'string' && /^\/(invite|l)\/[A-Za-z0-9_-]{20,100}$/.test(value)
    ? value
    : undefined
}

router.beforeEach(async (to: RouteLocationNormalized) => {
  const auth = useAuthStore()
  try {
    await auth.ensureLoaded()
  } catch (error) {
    // Opened offline or while the server is down: that's not the same as being logged out.
    const offline = error instanceof ApiError && error.code === NETWORK_ERROR
    if (to.meta.requiresAuth || to.name === 'home') {
      return { name: offline ? 'offline' : 'server-error', query: { redirect: to.fullPath } }
    }
  }
  if (to.meta.requiresAuth && !auth.isAuthenticated) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  if (to.meta.guestOnly && auth.isAuthenticated) {
    return safeRedirect(to.query.redirect) ?? { name: 'items' }
  }
  return true
})

export default router
