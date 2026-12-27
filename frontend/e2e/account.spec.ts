import AxeBuilder from '@axe-core/playwright'
import { expect, test, type Page } from '@playwright/test'

/** Deleting the account, on a mocked API. The backend side is covered by AccountDeletionIT. */

const ME = {
  id: 1,
  email: 'ania@example.com',
  displayName: 'Ania Nowak',
  locale: 'pl',
  emailVerified: true,
  hasPassword: true,
  linkedLogins: [{ provider: 'GOOGLE', email: 'ania@gmail.example' }],
}

async function mockApi(page: Page) {
  let deleted = false
  const answers: Record<string, unknown> = {
    '/api/me/items': { items: [], activeCount: 12, archiveCount: 2 },
    '/api/me/wishlists': { wishlists: [{}, {}, {}] },
    '/api/me/circles': { circles: [{}, {}], max: 5 },
    '/api/reservations': { active: [], ended: [], activeCount: 1, endedCount: 0 },
    '/api/notifications/unread-count': { count: 0 },
    '/api/public/early-access/config': { enabled: false, contactEmail: 'pomoc@example.com' },
  }
  await page.route(
    ({ pathname }) => pathname.startsWith('/api/'),
    (route) => {
      const request = route.request()
      const { pathname } = new URL(request.url())
      if (pathname === '/api/me' && request.method() === 'DELETE') {
        deleted = true
        return route.fulfill({ status: 204 })
      }
      if (pathname === '/api/me') {
        return deleted
          ? route.fulfill({ status: 401, json: { status: 401, code: 'UNAUTHORIZED' } })
          : route.fulfill({ json: ME })
      }
      if (pathname === '/api/me/reauthenticate') {
        return request.postDataJSON().password === 'dobre-haslo'
          ? route.fulfill({ status: 204 })
          : route.fulfill({ status: 400, json: { status: 400, code: 'CURRENT_PASSWORD_INVALID' } })
      }
      const answer = answers[pathname]
      return answer ? route.fulfill({ json: answer }) : route.fulfill({ status: 204 })
    },
  )
}

async function check(page: Page, name: string) {
  const tooWide = await page.evaluate(
    () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
  )
  expect(tooWide, `${name}: wider than the screen`).toBeLessThanOrEqual(0)
  const { violations } = await new AxeBuilder({ page })
    // Only on the dev server
    .exclude('.vue-devtools__anchor')
    .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
    .analyze()
  const found = violations.flatMap(({ id, nodes }) => nodes.map(({ html }) => `${id}: ${html}`))
  // The avatar's initials are a picture hidden from assistive technology, not the button's label.
  const initials = /^label-content-name-mismatch: .*data-testid="account-menu"/
  expect(
    found.filter((violation) => !initials.test(violation)),
    name,
  ).toEqual([])
  if (process.env.SHOTS) {
    await page.screenshot({
      path: `${process.env.SHOTS}/${test.info().project.name}-${name}.png`,
      fullPage: true,
    })
  }
}

test('deletes the account in three steps', async ({ page }) => {
  await mockApi(page)
  await page.addInitScript(() => {
    // The dev server's own panel floats over the bottom of a phone screen
    const style = document.createElement('style')
    style.textContent = '#__vue-devtools-container__ { display: none }'
    document.addEventListener('DOMContentLoaded', () => document.head.append(style))
  })
  await page.goto('/profile')
  await expect(page.getByTestId('to-delete-account')).toBeVisible()
  await check(page, 'profile')
  await page.getByTestId('to-delete-account').click()

  await expect(page.getByText('14 rzeczy')).toBeVisible()
  await expect(page.getByText('2 kręgi — członkowie stracą dostęp')).toBeVisible()
  await check(page, 'explain')
  await page.getByRole('button', { name: 'Dalej' }).click()

  await expect(page.getByRole('heading', { name: 'Potwierdź, że to Ty' })).toBeFocused()
  await page.getByLabel('Hasło', { exact: true }).fill('zle-haslo')
  await page.getByRole('button', { name: 'Dalej' }).click()
  await expect(page.getByText('Hasło jest nieprawidłowe.')).toBeVisible()
  await check(page, 'reauth')
  await page.getByLabel('Hasło', { exact: true }).fill('dobre-haslo')
  await page.getByRole('button', { name: 'Dalej' }).click()

  const submit = page.getByRole('button', { name: 'Usuń konto na zawsze' })
  await expect(submit).toBeDisabled()
  await check(page, 'confirm')
  await page.getByLabel('Wpisz USUŃ').fill('USUŃ')
  await submit.click()

  await expect(page.getByRole('heading', { name: 'Konto usunięte' })).toBeVisible()
  await check(page, 'deleted')
  await page.goto('/profile')
  await expect(page).toHaveURL(/\/login/)
})

test('says that the server is down instead of asking to log in, and recovers', async ({ page }) => {
  let down = true
  await mockApi(page)
  await page.route('**/api/me', (route) =>
    down ? route.fulfill({ status: 502, body: 'Bad Gateway' }) : route.fallback(),
  )
  await page.goto('/profile')
  await expect(page.getByRole('heading', { name: 'Coś poszło nie tak' })).toBeVisible()
  await check(page, 'server-error')
  down = false
  await page.getByRole('button', { name: 'Ponów' }).click()
  await expect(page).toHaveURL(/\/profile$/)

  await page.goto('/nie-ma-mnie')
  await expect(page.getByRole('link', { name: 'Przejdź do Moich rzeczy' })).toBeVisible()
  await check(page, 'not-found')
})
