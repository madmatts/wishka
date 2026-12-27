import AxeBuilder from '@axe-core/playwright'
import { expect, test, type BrowserContext, type Page } from '@playwright/test'

const NOW = new Date().toISOString()
const ME = {
  id: 1,
  email: 'tomek@example.com',
  displayName: 'Tomek Nowak',
  locale: 'pl',
  emailVerified: true,
  hasPassword: true,
  linkedLogins: [],
}
const NOTIFICATIONS = [
  {
    id: 3,
    type: 'RESERVATION_CONFLICT_REQUEST',
    params: { askerName: 'Marta', askerEmail: 'marta@example.com', itemName: 'Słuchawki Sony' },
    path: '/reservations',
    read: false,
    createdAt: NOW,
  },
  {
    id: 2,
    type: 'SHARED_LIST_ITEM_ADDED',
    params: { ownerName: 'Ania', listName: 'Urodziny Ani', count: '2' },
    path: '/shared/lists/5',
    read: true,
    createdAt: NOW,
  },
]
const PREFERENCES = ['CIRCLE_INVITATION_RECEIVED', 'RESERVATION_CONFIRMED'].map((type) => ({
  type,
  email: true,
  inApp: true,
  push: true,
}))

/** The whole API, mocked; anything not listed is an empty answer. */
async function mockApi(target: Page | BrowserContext) {
  const answers: Record<string, unknown> = {
    '/api/me': ME,
    '/api/me/items': { items: [], activeCount: 0, archiveCount: 0 },
    '/api/notifications': { notifications: NOTIFICATIONS, nextBefore: null, unreadCount: 1 },
    '/api/notifications/unread-count': { count: 1 },
    '/api/me/notification-preferences': { preferences: PREFERENCES },
    '/api/push/vapid-public-key': { publicKey: 'BKey' },
    '/api/reservations': { active: [], ended: [], activeCount: 0, endedCount: 0 },
    '/api/me/items/preview': {
      outcome: 'NOT_FOUND',
      url: 'https://www.x-kom.pl/p/1',
      name: null,
      description: null,
      price: null,
      currency: null,
      imageId: null,
      imageUrl: null,
      missing: ['NAME', 'PRICE', 'IMAGE', 'DESCRIPTION'],
    },
  }
  await target.route('**/api/**', (route) => {
    const { pathname } = new URL(route.request().url())
    const answer = answers[pathname]
    return answer ? route.fulfill({ json: answer }) : route.fulfill({ status: 204 })
  })
}

async function expectAccessible(page: Page) {
  const { violations } = await new AxeBuilder({ page })
    .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
    .analyze()
  const found = violations.flatMap(({ id, nodes }) => nodes.map(({ html }) => `${id}: ${html}`))
  // The avatar's initials are a picture hidden from assistive technology, not the button's label.
  const initials = /^label-content-name-mismatch: .*data-testid="account-menu"/
  expect(found.filter((violation) => !initials.test(violation))).toEqual([])
}

test('the bell leads to the notifications and on to what they are about', async ({
  page,
  isMobile,
}) => {
  await mockApi(page)
  await page.goto('/items')
  const bell = page.getByTestId('bell').filter({ visible: true })
  await expect(bell).toHaveAccessibleName('Powiadomienia, nieprzeczytane: 1')
  await bell.click()
  // eslint-disable-next-line playwright/no-conditional-in-test -- a page on mobile, a dropdown on desktop
  const list = isMobile ? page.locator('main') : page.getByTestId('notifications-dropdown')
  await expect(list).toContainText('Ania: 2 nowe rzeczy na liście Urodziny Ani.')
  await expectAccessible(page)

  await list.getByTestId('notification').first().click()
  await expect(page).toHaveURL(/\/reservations$/)
  await expect(page.getByTestId('notifications-dropdown')).toBeHidden()
})

test('the main pages have no accessibility violations', async ({ page }) => {
  await mockApi(page)
  for (const path of [
    '/items',
    '/notifications',
    '/profile/notifications',
    '/install',
    '/profile',
  ]) {
    await page.goto(path)
    await expect(page.locator('h1').filter({ visible: true })).toBeVisible()
    await expect(page.locator('[aria-busy="true"]')).toHaveCount(0)
    await expectAccessible(page)
  }
})

test('a link shared from another app opens the add form with it', async ({ page }) => {
  await mockApi(page)
  await page.goto('/share?title=Procesor&text=Zobacz%20https%3A%2F%2Fwww.x-kom.pl%2Fp%2F1')
  await expect(page).toHaveURL(/\/items\/new\?source=share&url=/)
  await expect(page.getByText('Link z udostępniania')).toBeVisible()
  await expect(page.getByLabel('Link do produktu')).toHaveValue('https://www.x-kom.pl/p/1')
})

test.describe('on an iPhone', () => {
  test.use({
    userAgent:
      'Mozilla/5.0 (iPhone; CPU iPhone OS 18_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Mobile/15E148 Safari/604.1',
  })

  test('Safari explains how to install the app before push', async ({ page }) => {
    await mockApi(page)
    await page.goto('/items')
    await page.getByTestId('push-card').getByRole('link', { name: 'Pokaż jak' }).click()
    await expect(page.getByText('Do ekranu początkowego', { exact: false }).first()).toBeVisible()
  })

  test('the installed app no longer asks to install', async ({ page }) => {
    await mockApi(page)
    await page.addInitScript(() => {
      const original = window.matchMedia.bind(window)
      window.matchMedia = (query) =>
        query === '(display-mode: standalone)'
          ? ({ ...original(query), matches: true } as MediaQueryList)
          : original(query)
    })
    await page.goto('/items')
    await expect(page.getByTestId('items-empty')).toBeVisible()
    await expect(page.getByRole('link', { name: 'Pokaż jak' })).toHaveCount(0)
  })
})

test.describe('with the service worker', () => {
  // The worker exists only in the production build, which CI serves (CI=1 npm run test:e2e).
  test.skip(!process.env.CI, 'needs the production build')
  test.use({ serviceWorkers: 'allow' })

  test('the app opens offline, says so, and keeps no API answers', async ({ page, context }) => {
    await mockApi(context)
    await page.goto('/items')
    await page.evaluate(() => navigator.serviceWorker.ready.then(() => undefined))
    const cached = await page.evaluate(async () => {
      const urls: string[] = []
      for (const name of await caches.keys()) {
        urls.push(...(await (await caches.open(name)).keys()).map(({ url }) => url))
      }
      return urls
    })
    expect(cached.length).toBeGreaterThan(10)
    expect(cached.filter((url) => url.includes('/api/'))).toEqual([])

    await context.unroute('**/api/**')
    await context.setOffline(true)
    await expect(page.getByTestId('offline-banner')).toBeVisible()
    await page.reload()
    await expect(page.getByRole('heading', { name: 'Jesteś offline' })).toBeVisible()

    await mockApi(context)
    await context.setOffline(false)
    await expect(page).toHaveURL(/\/items$/)
    await expect(page.getByTestId('items-empty')).toBeVisible()
  })

  test('the manifest and its icons are served', async ({ request }) => {
    const manifest = await (await request.get('/manifest.webmanifest')).json()
    expect(manifest).toMatchObject({ name: 'Wishka', short_name: 'Wishka', display: 'standalone' })
    for (const { src } of manifest.icons) {
      const icon = await request.get(src)
      expect(icon.headers()['content-type']).toBe('image/png')
    }
  })
})
