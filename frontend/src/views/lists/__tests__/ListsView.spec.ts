import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { wishlistsApi } from '@/api/wishlists'
import { plugins, testRouter } from '@/views/__tests__/testing'
import ListsView from '../ListsView.vue'
import { summary } from './fixtures'

vi.mock('@/api/wishlists', () => ({
  wishlistsApi: {
    list: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    create: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
  },
}))

async function mountView() {
  const router = testRouter()
  await router.push('/lists')
  const wrapper = mount(ListsView, {
    global: { plugins: plugins('pl', router), stubs: { teleport: true } },
  })
  await flushPromises()
  return { wrapper, router }
}

describe('ListsView', () => {
  beforeEach(() => {
    vi.mocked(wishlistsApi.list).mockReset()
  })

  it('shows each list with its occasion, item count and sharing status', async () => {
    vi.mocked(wishlistsApi.list).mockResolvedValue({
      wishlists: [
        summary({
          shareLink: {
            token: 't',
            url: 'https://wishka.pl/l/t',
            createdAt: '2026-12-01T10:00:00Z',
          },
        }),
        summary({ id: 8, name: 'Pomysły na kiedyś', occasion: null, itemCount: 1 }),
        summary({
          id: 9,
          name: 'Parapetówka',
          occasion: 'OTHER',
          occasionLabel: 'Parapetówka',
          itemCount: 3,
        }),
      ],
    })

    const { wrapper } = await mountView()

    const cards = wrapper.findAll('[data-testid="list-card"]')
    expect(cards).toHaveLength(3)
    expect(cards[0]!.text()).toContain('Boże Narodzenie')
    expect(cards[0]!.text()).toContain('8 rzeczy')
    expect(cards[0]!.text()).toContain('Link publiczny')
    expect(cards[1]!.text()).toContain('Bez okazji')
    expect(cards[1]!.text()).toContain('1 rzecz')
    expect(cards[1]!.text()).toContain('Prywatna')
    expect(cards[2]!.text()).toContain('Parapetówka')
    expect(cards[2]!.text()).not.toContain('Inna')
  })

  it('names the circles a list is shared with instead of calling it private', async () => {
    vi.mocked(wishlistsApi.list).mockResolvedValue({
      wishlists: [
        summary({
          sharedWith: [
            { id: 1, name: 'Rodzina' },
            { id: 2, name: 'Praca' },
          ],
        }),
      ],
    })

    const { wrapper } = await mountView()

    const card = wrapper.get('[data-testid="list-card"]').text()
    expect(card).toContain('Rodzina, Praca')
    expect(card).not.toContain('Prywatna')
  })

  it('never shows anything about reservations on the owner view (golden rule 1)', async () => {
    vi.mocked(wishlistsApi.list).mockResolvedValue({ wishlists: [summary()] })

    const { wrapper } = await mountView()

    expect(wrapper.html().toLowerCase()).not.toMatch(/rezerw|reserv/)
  })

  it('shows the empty state and the error state with retry', async () => {
    vi.mocked(wishlistsApi.list).mockResolvedValueOnce({ wishlists: [] })
    const { wrapper } = await mountView()
    expect(wrapper.get('[data-testid="lists-empty"]').text()).toContain('Zrób pierwszą listę')

    vi.mocked(wishlistsApi.list).mockRejectedValueOnce(new Error('offline'))
    const failing = await mountView()
    expect(failing.wrapper.text()).toContain('Nie udało się wczytać list')

    vi.mocked(wishlistsApi.list).mockResolvedValueOnce({ wishlists: [summary()] })
    await failing.wrapper.get('[role="alert"] button').trigger('click')
    await flushPromises()
    expect(failing.wrapper.findAll('[data-testid="list-card"]')).toHaveLength(1)
  })
})
