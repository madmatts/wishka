import { expect, test } from '@playwright/test'

/**
 * A real push event in a real service worker. Its own file, because it needs the full Chromium (the default headless
 * shell has no notifications) and the production build (CI=1 npm run test:e2e).
 */
test.use({ channel: 'chromium', serviceWorkers: 'allow' })
test.skip(!process.env.CI, 'needs the production build')

const ME = {
  id: 1,
  email: 'tomek@example.com',
  displayName: 'Tomek Nowak',
  locale: 'pl',
  emailVerified: true,
  hasPassword: true,
  linkedLogins: [],
}

test('a push is shown and refreshes the bell', async ({ page, context }) => {
  await context.grantPermissions(['notifications'])
  await context.route('**/api/**', (route) =>
    new URL(route.request().url()).pathname === '/api/me'
      ? route.fulfill({ json: ME })
      : route.fulfill({ status: 204 }),
  )
  await page.goto('/items')
  await page.evaluate(() => navigator.serviceWorker.ready.then(() => undefined))
  const cdp = await context.newCDPSession(page)
  const registered = new Promise<string>((resolve) =>
    cdp.on('ServiceWorker.workerRegistrationUpdated', ({ registrations }) => {
      const [registration] = registrations
      if (registration) {
        resolve(registration.registrationId)
      }
    }),
  )
  await cdp.send('ServiceWorker.enable')
  const registrationId = await registered
  const refreshed = page.waitForRequest('**/api/notifications/unread-count')
  await cdp.send('ServiceWorker.deliverPushMessage', {
    origin: new URL(page.url()).origin,
    registrationId,
    data: JSON.stringify({
      title: 'Wishka',
      body: 'Marta pyta o Twoją rezerwację: Kubek.',
      path: 'https://evil.example/',
      tag: 'wishka-1',
    }),
  })
  await refreshed
  const shown = () =>
    page.evaluate(async () => {
      const registration = await navigator.serviceWorker.ready
      return (await registration.getNotifications()).map(({ title, body, data }) => ({
        title,
        body,
        data: data as unknown,
      }))
    })
  await expect.poll(shown).toEqual([
    {
      title: 'Wishka',
      body: 'Marta pyta o Twoją rezerwację: Kubek.',
      data: { path: '/notifications' },
    },
  ])
})
