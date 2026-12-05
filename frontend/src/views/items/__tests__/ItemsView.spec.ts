import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { itemsApi } from '@/api/items'
import { plugins, testRouter } from '@/views/__tests__/testing'
import ItemsView from '../ItemsView.vue'
import { ownerItem } from './fixtures'

vi.mock('@/api/items', () => ({
  itemsApi: {
    list: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    setStatus: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    remove: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
  },
}))

async function mountAt(path: string) {
  const router = testRouter()
  await router.push(path)
  const wrapper = mount(ItemsView, {
    global: { plugins: plugins('pl', router), stubs: { teleport: true } },
  })
  await flushPromises()
  return { wrapper, router }
}

describe('ItemsView', () => {
  beforeEach(() => {
    vi.mocked(itemsApi.list).mockReset()
    vi.mocked(itemsApi.setStatus).mockReset()
  })

  it('lists active items with price, shop and priority', async () => {
    vi.mocked(itemsApi.list).mockResolvedValue({
      items: [
        ownerItem(),
        ownerItem({ id: 2, name: 'Sweter', url: null, price: null, priority: 'NICE_TO_HAVE' }),
      ],
      activeCount: 2,
      archiveCount: 1,
    })

    const { wrapper } = await mountAt('/items')

    const cards = wrapper.findAll('[data-testid="item-card"]')
    expect(cards).toHaveLength(2)
    expect(cards[0]!.text()).toContain('mediaexpert.pl')
    expect(cards[0]!.text().replace(/\s/g, ' ')).toContain('1299,00 zł')
    expect(cards[0]!.text()).toContain('Muszę mieć')
    expect(cards[1]!.text()).toContain('dodane ręcznie')
    expect(wrapper.text()).toContain('Aktywne (2)')
    expect(wrapper.text()).toContain('Archiwum (1)')
    expect(itemsApi.list).toHaveBeenCalledWith('ACTIVE')
  })

  it('never shows anything about reservations on the owner view (golden rule 1)', async () => {
    vi.mocked(itemsApi.list).mockResolvedValue({
      items: [ownerItem()],
      activeCount: 1,
      archiveCount: 0,
    })

    const { wrapper } = await mountAt('/items')

    expect(wrapper.html().toLowerCase()).not.toMatch(/rezerw|reserv/)
  })

  it('shows the empty state for a new account', async () => {
    vi.mocked(itemsApi.list).mockResolvedValue({ items: [], activeCount: 0, archiveCount: 0 })

    const { wrapper } = await mountAt('/items')

    expect(wrapper.get('[data-testid="items-empty"]').text()).toContain(
      'Dodaj swoje pierwsze życzenie',
    )
  })

  it('shows the archive with status and restores an item', async () => {
    const bought = ownerItem({ status: 'BOUGHT_BY_OWNER' })
    vi.mocked(itemsApi.list).mockResolvedValue({ items: [bought], activeCount: 0, archiveCount: 1 })
    vi.mocked(itemsApi.setStatus).mockResolvedValue({ ...bought, status: 'ACTIVE' })

    const { wrapper } = await mountAt('/items?view=archive')

    expect(itemsApi.list).toHaveBeenCalledWith('ARCHIVE')
    const card = wrapper.get('[data-testid="archived-item"]')
    expect(card.text()).toContain('Kupione samodzielnie')
    await card.get('button').trigger('click')
    await flushPromises()
    expect(itemsApi.setStatus).toHaveBeenCalledWith(1, 'ACTIVE')
  })

  it('shows a retry banner when loading fails', async () => {
    vi.mocked(itemsApi.list).mockRejectedValue(new Error('offline'))

    const { wrapper } = await mountAt('/items')

    expect(wrapper.get('[role="alert"]').text()).toContain('Nie udało się wczytać Twoich rzeczy')
  })
})
