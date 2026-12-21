import { expect, test, type Page } from '@playwright/test'

const GIFT = {
  url: 'https://www.sklep.example/p/1',
  imageUrl: null,
  description: null,
  price: 249,
  currency: 'PLN',
  priority: 'MUST_HAVE',
}
const LIST = {
  name: 'Urodziny Ani',
  ownerName: 'Ania Nowak',
  occasion: 'BIRTHDAY',
  occasionLabel: null,
  occasionDate: '2099-03-14',
}

/** Like the smoke tests: the API is mocked, only the UI wiring is checked. */
async function mockApi(page: Page) {
  let reserved = false
  const status = () =>
    reserved
      ? { status: 'RESERVED_BY_YOU', dueAt: '2099-03-14T22:59:59Z' }
      : { status: 'AVAILABLE', dueAt: null }

  await page.route(
    (url) => url.pathname.startsWith('/api/'),
    (route) => route.fulfill({ status: 204 }),
  )
  await page.route('**/api/me', (route) =>
    route.fulfill({
      json: {
        id: 2,
        email: 'tomek@example.com',
        displayName: 'Tomek',
        locale: 'pl',
        emailVerified: true,
        hasPassword: true,
        linkedLogins: [],
      },
    }),
  )
  await page.route('**/api/shared/lists/5', (route) =>
    route.fulfill({
      json: {
        id: 5,
        ...LIST,
        items: [
          { id: 1, name: 'Puzzle 1000 elementów', ...GIFT, reservation: status() },
          {
            id: 2,
            name: 'Kubek',
            ...GIFT,
            reservation: { status: 'RESERVED', dueAt: null },
          },
        ],
      },
    }),
  )
  await page.route('**/api/shared/lists/5/items/1/reservation', (route) => {
    reserved = true
    return route.fulfill({ status: 201, json: { id: 7, dueAt: '2099-03-14T22:59:59Z' } })
  })
  await page.route('**/api/reservations', (route) =>
    route.fulfill({
      json: {
        activeCount: 1,
        active: [
          {
            ownerName: LIST.ownerName,
            listName: LIST.name,
            occasion: LIST.occasion,
            occasionLabel: null,
            occasionDate: LIST.occasionDate,
            reservations: [
              {
                id: 7,
                itemName: 'Puzzle 1000 elementów',
                url: GIFT.url,
                imageUrl: null,
                price: 249,
                currency: 'PLN',
                status: 'CONFIRMED',
                dueDate: '2099-03-14',
                cancellable: true,
                ownerAction: null,
                changes: {
                  previousName: null,
                  priceChanged: true,
                  previousPrice: 199,
                  previousCurrency: 'PLN',
                  linkChanged: false,
                  descriptionChanged: false,
                },
              },
            ],
          },
        ],
        endedCount: 0,
        ended: [],
      },
    }),
  )
}

test('a circle member reserves a gift and finds it in "My reservations"', async ({ page }) => {
  await mockApi(page)
  await page.goto('/shared/lists/5')

  await page.getByRole('button', { name: 'Rezerwuję: Puzzle 1000 elementów' }).click()
  const dialog = page.getByRole('dialog', { name: 'Zarezerwować prezent?' })
  await expect(dialog).toContainText('Ania Nowak się nie dowie')
  await dialog.getByRole('button', { name: 'Rezerwuję' }).click()

  await expect(page.getByText('Zarezerwowano. Kupisz do 14.03.2099.')).toBeVisible()
  await page.getByRole('link', { name: 'Zarządzaj rezerwacją: Puzzle 1000 elementów' }).click()

  await expect(page).toHaveURL(/\/reservations$/)
  await expect(page.getByTestId('owner-changes')).toContainText('Cena: 199,00 zł → 249,00 zł')
})

test('asking the reserver says that my email is shared', async ({ page }) => {
  await mockApi(page)
  await page.goto('/shared/lists/5')

  await page.getByRole('button', { name: 'Zapytaj rezerwującego: Kubek' }).click()
  const dialog = page.getByRole('dialog', { name: 'Zapytaj rezerwującego' })
  await expect(dialog.getByRole('note')).toContainText('Twoje imię i e-mail zostaną przekazane')
  await dialog.getByLabel(/Wiadomość/).fill('Kupimy razem?')
  await dialog.getByRole('button', { name: 'Wyślij' }).click()

  await expect(page.getByRole('dialog', { name: 'Wiadomość wysłana' })).toBeVisible()
})
