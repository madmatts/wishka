import { expect, test, type Page } from '@playwright/test'

const ME = {
  id: 1,
  email: 'ania@example.com',
  displayName: 'Ania Nowak',
  locale: 'pl',
  emailVerified: false,
  hasPassword: true,
  linkedLogins: [],
}

/** The smoke tests mock the API: they check the UI wiring, not the backend. */
async function mockApi(page: Page, options: { loggedIn: boolean }) {
  let loggedIn = options.loggedIn
  await page.route('**/api/public/auth/config', (route) =>
    route.fulfill({ json: { googleEnabled: false } }),
  )
  await page.route('**/api/public/early-access/config', (route) =>
    route.fulfill({ json: { enabled: false, contactEmail: 'kontakt@example.test' } }),
  )
  await page.route('**/api/auth/csrf', (route) => route.fulfill({ status: 204 }))
  await page.route('**/api/me', (route) =>
    loggedIn
      ? route.fulfill({ json: ME })
      : route.fulfill({
          status: 401,
          contentType: 'application/problem+json',
          json: { status: 401, code: 'UNAUTHORIZED' },
        }),
  )
  await page.route('**/api/auth/login', (route) => {
    loggedIn = true
    return route.fulfill({ status: 204 })
  })
  await mockItems(page)
}

const PIXEL_PNG = Buffer.from(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==',
  'base64',
)

/** A tiny in-memory item pool behind `/api/me/items`, `/api/me/items/preview` and `/api/images`. */
async function mockItems(page: Page) {
  const items: Record<string, unknown>[] = []
  await page.route('**/api/images/**', (route) =>
    route.fulfill({ contentType: 'image/png', body: PIXEL_PNG }),
  )
  await page.route('**/api/me/items/preview', (route) =>
    route.fulfill({
      json: {
        outcome: 'FOUND',
        url: 'https://www.x-kom.pl/p/1179921-procesor',
        name: 'Intel Core i7-14700K',
        description: 'Procesor',
        price: 1399,
        currency: 'PLN',
        imageId: '0b6c3a1e-1111-4222-8333-444455556666',
        imageUrl: '/api/images/0b6c3a1e-1111-4222-8333-444455556666.jpg',
        missing: [],
      },
    }),
  )
  await page.route(/\/api\/me\/items(\?.*)?$/, (route) => {
    if (route.request().method() === 'POST') {
      const body = route.request().postDataJSON() as Record<string, unknown>
      const now = new Date().toISOString()
      const created = {
        ...body,
        id: items.length + 1,
        imageUrl: body.imageId ? `/api/images/${String(body.imageId)}.jpg` : null,
        status: 'ACTIVE',
        statusChangedAt: now,
        createdAt: now,
        updatedAt: now,
      }
      items.unshift(created)
      return route.fulfill({ status: 201, json: created })
    }
    const archive = route.request().url().includes('view=ARCHIVE')
    return route.fulfill({
      json: { items: archive ? [] : items, activeCount: items.length, archiveCount: 0 },
    })
  })
}

test('anonymous visitor lands on the Polish login page and can switch to English', async ({
  page,
}) => {
  await mockApi(page, { loggedIn: false })

  await page.goto('/')

  await expect(page).toHaveURL(/\/login/)
  await expect(page.locator('html')).toHaveAttribute('lang', 'pl')
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Zaloguj się')

  await page.getByTestId('language-toggle').click()

  await expect(page.locator('html')).toHaveAttribute('lang', 'en')
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Log in')
})

test('logging in opens the app with the email verification banner', async ({ page }) => {
  await mockApi(page, { loggedIn: false })
  await page.goto('/login')

  await page.getByLabel('Adres e-mail').fill('ania@example.com')
  await page.getByLabel('Hasło', { exact: true }).fill('kot-w-butach-27')
  await page.getByRole('button', { name: 'Zaloguj się' }).click()

  await expect(page).toHaveURL(/\/items/)
  await expect(page.getByTestId('verify-banner')).toContainText('ania@example.com')
  // Desktop shows the sidebar ("Moje rzeczy" + item count), mobile the bottom navigation ("Rzeczy").
  const nav = page.getByRole('navigation', { name: 'Nawigacja główna' })
  await expect(nav.getByRole('link', { name: /^(Moje rzeczy|Rzeczy)( \d+)?$/ })).toBeVisible()
})

test('wrong credentials show the translated error', async ({ page }) => {
  await mockApi(page, { loggedIn: false })
  await page.route('**/api/auth/login', (route) =>
    route.fulfill({
      status: 401,
      contentType: 'application/problem+json',
      json: { status: 401, code: 'INVALID_CREDENTIALS' },
    }),
  )
  await page.goto('/login')

  await page.getByLabel('Adres e-mail').fill('ania@example.com')
  await page.getByLabel('Hasło', { exact: true }).fill('wrong-password')
  await page.getByRole('button', { name: 'Zaloguj się' }).click()

  await expect(page.getByRole('alert')).toContainText('Nie udało się zalogować')
})

test('a pasted product link becomes an item with the shop photo', async ({ page }) => {
  await mockApi(page, { loggedIn: true })
  await page.goto('/items/new?url=https://www.x-kom.pl/p/1179921-procesor')

  await expect(page.getByTestId('outcome-banner')).toContainText('Mamy wszystkie dane')
  await expect(page.getByLabel('Nazwa *')).toHaveValue('Intel Core i7-14700K')
  await page.getByRole('button', { name: 'Zapisz rzecz' }).click()

  await expect(page).toHaveURL(/\/items$/)
  const card = page.getByTestId('item-card').first()
  await expect(card).toContainText('Intel Core i7-14700K')
  await expect(card).toContainText('x-kom.pl')
  // The photo is our own copy, never the shop's server (CLAUDE.md §6).
  await expect(card.locator('img')).toHaveAttribute('src', /^\/api\/images\//)
})
