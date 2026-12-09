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
      ].map((name) => ({ path: `/${name}`, name, component: stub })),
      { path: '/items/new', name: 'item-new', component: stub },
      { path: '/items/:id', name: 'item', component: stub },
      { path: '/items/:id/edit', name: 'item-edit', component: stub },
    ],
  })
}

export function plugins(locale: 'pl' | 'en' = 'pl', router: Router = testRouter()) {
  const pinia = createPinia()
  setActivePinia(pinia)
  return [pinia, router, createAppI18n(locale)]
}
