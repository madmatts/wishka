import { createPinia, setActivePinia } from 'pinia'
import { createRouter, createMemoryHistory, type Router } from 'vue-router'

import { createAppI18n } from '@/i18n'

/** A router with the named routes the views link to; components are stubs. */
export function testRouter(): Router {
  const stub = { template: '<div />' }
  return createRouter({
    history: createMemoryHistory(),
    routes: [
      ...[
        'login',
        'register',
        'forgot-password',
        'items',
        'check-inbox',
        'privacy',
        'profile',
        'notifications',
        'early-access',
        'shared',
        'reservations',
      ].map((name) => ({ path: `/${name}`, name, component: stub })),
      { path: '/profile/notifications', name: 'notification-preferences', component: stub },
      { path: '/profile/delete', name: 'account-delete', component: stub },
      { path: '/account-deleted', name: 'account-deleted', component: stub },
      { path: '/install', name: 'install-ios', component: stub },
      { path: '/items/new', name: 'item-new', component: stub },
      { path: '/items/:id', name: 'item', component: stub },
      { path: '/items/:id/edit', name: 'item-edit', component: stub },
      { path: '/lists', name: 'lists', component: stub },
      { path: '/lists/new', name: 'list-new', component: stub },
      { path: '/lists/:id', name: 'list', component: stub },
      { path: '/lists/:id/edit', name: 'list-edit', component: stub },
      { path: '/', name: 'home', component: stub },
      { path: '/circles', name: 'circles', component: stub },
      { path: '/circles/:id', name: 'circle', component: stub },
      { path: '/shared/lists/:id', name: 'shared-list', component: stub },
      { path: '/shared/lists/:id/items/:itemId', name: 'shared-item', component: stub },
      { path: '/l/:token', name: 'public-list', component: stub },
      { path: '/invite/:token', name: 'invitation', component: stub },
    ],
  })
}

export function plugins(locale: 'pl' | 'en' = 'pl', router: Router = testRouter()) {
  const pinia = createPinia()
  setActivePinia(pinia)
  return [pinia, router, createAppI18n(locale)]
}
