/// <reference lib="webworker" />
import { cleanupOutdatedCaches, matchPrecache, precacheAndRoute } from 'workbox-precaching'
import { NavigationRoute, registerRoute } from 'workbox-routing'

import { safePath, type PushPayload, type WorkerMessage } from './pwa/messages'

/**
 * The service worker: offline app shell and push notifications.
 *
 * Only the build's own files are cached. API responses never are: on a shared device they'd outlive the login and
 * could show one person what another one reserved (golden rule 1).
 *
 * It doesn't take over from an older version while tabs are open: those keep the files they were built with. Pages
 * come from the network first, so a new deploy is still seen at once.
 */
declare const self: ServiceWorkerGlobalScope & {
  __WB_MANIFEST: { url: string; revision: string }[]
}

precacheAndRoute(self.__WB_MANIFEST)
cleanupOutdatedCaches()

registerRoute(
  new NavigationRoute(
    async ({ request }) => {
      try {
        return await fetch(request)
      } catch (offline) {
        const shell = await matchPrecache('/index.html')
        if (shell) {
          return shell
        }
        throw offline
      }
    },
    // The backend's own pages (Google login redirects) are none of our business.
    { denylist: [/^\/api\//, /^\/oauth2\//, /^\/login\/oauth2\//] },
  ),
)

self.addEventListener('push', (event) => {
  const payload = event.data?.json() as PushPayload | undefined
  if (!payload) {
    return
  }
  event.waitUntil(
    Promise.all([
      // Always shown, also with the app open: iOS cancels the permission of apps that stay silent.
      self.registration.showNotification(payload.title, {
        body: payload.body,
        tag: payload.tag,
        icon: '/icons/push-icon-96.png',
        badge: '/icons/push-badge-96.png',
        data: { path: safePath(payload.path) },
      }),
      tellPages({ type: 'notification-arrived' }),
    ]),
  )
})

self.addEventListener('notificationclick', (event) => {
  event.notification.close()
  const path = safePath((event.notification.data as { path?: unknown } | null)?.path)
  event.waitUntil(openApp(path))
})

/** Reuses an open tab (the router changes the page, nothing reloads) or opens a new one. */
async function openApp(path: string): Promise<void> {
  const [page] = await pages()
  if (page) {
    await page.focus()
    page.postMessage({ type: 'open', path } satisfies WorkerMessage)
    return
  }
  await self.clients.openWindow(path)
}

async function tellPages(message: WorkerMessage): Promise<void> {
  for (const page of await pages()) {
    page.postMessage(message)
  }
}

function pages(): Promise<readonly WindowClient[]> {
  return self.clients.matchAll({ type: 'window', includeUncontrolled: true })
}
