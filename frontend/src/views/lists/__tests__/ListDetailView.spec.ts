import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { itemsApi } from '@/api/items'
import { wishlistsApi } from '@/api/wishlists'
import { ownerItem } from '@/views/items/__tests__/fixtures'
import { plugins, testRouter } from '@/views/__tests__/testing'
import ListDetailView from '../ListDetailView.vue'
import { detail } from './fixtures'

vi.mock('@/api/wishlists', () => ({
  wishlistsApi: {
    get: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    setItems: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    addItem: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    removeItem: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    createShareLink: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    revokeShareLink: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    update: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    shares: vi.fn<(...args: unknown[]) => Promise<unknown>>().mockResolvedValue({ circles: [] }),
    setShares: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
  },
}))
vi.mock('@/api/items', () => ({
  itemsApi: {
    list: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    setStatus: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    remove: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
  },
}))

const kubek = ownerItem({ id: 1, name: 'Kubek' })
const sweter = ownerItem({ id: 2, name: 'Sweter', url: null, price: null })
const lampka = ownerItem({ id: 3, name: 'Lampka' })

async function mountView(fromPublicLink = false) {
  const router = testRouter()
  await router.push('/lists/7')
  const wrapper = mount(ListDetailView, {
    props: { id: 7, fromPublicLink },
    attachTo: document.body,
    global: { plugins: plugins('pl', router), stubs: { teleport: true } },
  })
  await flushPromises()
  return { wrapper, router }
}

function buttonWithText(text: string): HTMLButtonElement {
  const button = [...document.querySelectorAll('button')].find((b) => b.textContent?.includes(text))
  if (!button) {
    throw new Error(`No button "${text}"`)
  }
  return button
}

describe('ListDetailView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    document.body.innerHTML = ''
  })

  it('shows the items in the list order, with no reservation data (golden rule 1)', async () => {
    vi.mocked(wishlistsApi.get).mockResolvedValue(detail({ items: [sweter, kubek] }))

    const { wrapper } = await mountView()

    const names = wrapper.findAll('[data-testid="item-card"] h3').map((h) => h.text())
    expect(names).toEqual(['Sweter', 'Kubek'])
    expect(wrapper.text()).toContain('Boże Narodzenie')
    expect(wrapper.html().toLowerCase()).not.toMatch(/rezerw|reserv/)
  })

  it('adds items picked from the pool after the ones already on the list', async () => {
    vi.mocked(wishlistsApi.get).mockResolvedValue(detail({ items: [kubek] }))
    vi.mocked(itemsApi.list).mockResolvedValue({
      items: [kubek, sweter, lampka],
      activeCount: 3,
      archiveCount: 0,
    })
    vi.mocked(wishlistsApi.setItems).mockResolvedValue(detail({ items: [kubek, lampka] }))

    const { wrapper } = await mountView()
    buttonWithText('Z moich rzeczy').click()
    await flushPromises()

    const rows = [...document.querySelectorAll('[data-testid="picker-item"]')]
    expect(rows[0]!.textContent).toContain('Już na tej liście')
    expect(rows[0]!.querySelector('input')!.disabled).toBe(true)
    const lampkaBox = rows[2]!.querySelector('input')!
    lampkaBox.click()
    await flushPromises()
    ;(document.querySelector('[data-testid="picker-add"]') as HTMLButtonElement).click()
    await flushPromises()

    expect(wishlistsApi.setItems).toHaveBeenCalledWith(7, [1, 3])
    expect(wrapper.findAll('[data-testid="item-card"]')).toHaveLength(2)
  })

  it('removes an item from the list after asking', async () => {
    vi.mocked(wishlistsApi.get).mockResolvedValue(detail({ items: [kubek, sweter] }))
    vi.mocked(wishlistsApi.removeItem).mockResolvedValue(detail({ items: [sweter] }))

    const { wrapper } = await mountView()
    await wrapper.findAll('[data-testid="item-menu"]')[0]!.trigger('click')
    buttonWithText('Usuń z listy').click()
    await flushPromises()
    expect(document.body.textContent).toContain('„Kubek” zniknie z listy „Gwiazdka 2027”')
    buttonWithText('Usuń z listy').click()
    await flushPromises()

    expect(wishlistsApi.removeItem).toHaveBeenCalledWith(7, 1)
    expect(wrapper.findAll('[data-testid="item-card"]')).toHaveLength(1)
  })

  it('reorders with the accessible buttons and saves on Done', async () => {
    vi.mocked(wishlistsApi.get).mockResolvedValue(detail({ items: [kubek, sweter, lampka] }))
    vi.mocked(wishlistsApi.setItems).mockResolvedValue(detail({ items: [sweter, kubek, lampka] }))

    const { wrapper } = await mountView()
    buttonWithText('Zmień kolejność').click()
    await flushPromises()
    await wrapper.get('[aria-label="Przesuń niżej: Kubek"]').trigger('click')
    expect(wrapper.text()).toContain('„Kubek”: pozycja 2 z 3.')
    buttonWithText('Gotowe').click()
    await flushPromises()

    expect(wishlistsApi.setItems).toHaveBeenCalledWith(7, [2, 1, 3])
    expect(wrapper.findAll('[data-testid="reorder-item"]')).toHaveLength(0)
  })

  it('creates the public link and shows it for copying', async () => {
    vi.mocked(wishlistsApi.get).mockResolvedValue(detail({ items: [kubek] }))
    vi.mocked(wishlistsApi.createShareLink).mockResolvedValue(
      detail({
        items: [kubek],
        shareLink: {
          token: 'abc',
          url: 'https://wishka.pl/l/abc',
          createdAt: '2026-12-12T10:00:00Z',
        },
      }),
    )

    await mountView()
    buttonWithText('Udostępnij listę').click()
    await flushPromises()
    ;(document.querySelector('[data-testid="share-create"]') as HTMLButtonElement).click()
    await flushPromises()

    expect(wishlistsApi.createShareLink).toHaveBeenCalledWith(7)
    expect((document.querySelector('[data-testid="share-url"]') as HTMLInputElement).value).toBe(
      'https://wishka.pl/l/abc',
    )
  })

  it('shares the list with a circle as soon as the switch is flipped', async () => {
    const family = { id: 3, name: 'Rodzina', memberCount: 6, shared: false }
    const work = { id: 4, name: 'Praca', memberCount: 3, shared: true }
    vi.mocked(wishlistsApi.get).mockResolvedValue(
      detail({ items: [kubek], sharedWith: [{ id: 4, name: 'Praca' }] }),
    )
    vi.mocked(wishlistsApi.shares).mockResolvedValueOnce({ circles: [family, work] })
    vi.mocked(wishlistsApi.setShares).mockResolvedValue({
      circles: [{ ...family, shared: true }, work],
    })

    const { wrapper } = await mountView()
    expect(wrapper.get('[data-testid="share-status"]').text()).toBe('Udostępniona: Praca')
    buttonWithText('Udostępnij listę').click()
    await flushPromises()
    const rows = document.querySelectorAll('[data-testid="share-circle"]')
    expect(rows[0]!.textContent).toContain('6 osób')
    rows[0]!.querySelector('input')!.click()
    await flushPromises()

    expect(wishlistsApi.setShares).toHaveBeenCalledWith(7, [3, 4])
    expect(wrapper.get('[data-testid="share-status"]').text()).toBe('Udostępniona: Rodzina, Praca')
  })

  it('puts the switch back when sharing fails', async () => {
    vi.mocked(wishlistsApi.get).mockResolvedValue(detail({ items: [kubek] }))
    vi.mocked(wishlistsApi.shares).mockResolvedValueOnce({
      circles: [{ id: 3, name: 'Rodzina', memberCount: 1, shared: false }],
    })
    vi.mocked(wishlistsApi.setShares).mockRejectedValue(new Error('offline'))

    await mountView()
    buttonWithText('Udostępnij listę').click()
    await flushPromises()
    const input = document.querySelector<HTMLInputElement>('[data-testid="share-circle"] input')!
    input.click()
    await flushPromises()

    expect(input.checked).toBe(false)
    expect(input.disabled).toBe(false)
  })

  it('suggests creating a circle when there are none', async () => {
    vi.mocked(wishlistsApi.get).mockResolvedValue(detail({ items: [kubek] }))

    await mountView()
    buttonWithText('Udostępnij listę').click()
    await flushPromises()

    expect(document.querySelector('[data-testid="share-no-circles"]')!.textContent).toContain(
      'Załóż krąg',
    )
  })

  it('explains the owner view when it was opened from the own public link', async () => {
    vi.mocked(wishlistsApi.get).mockResolvedValue(detail({ items: [kubek] }))

    const { wrapper } = await mountView(true)

    expect(wrapper.get('[data-testid="own-link-hint"]').text()).toContain(
      'Tak widzą Twoją listę inni',
    )
  })
})
