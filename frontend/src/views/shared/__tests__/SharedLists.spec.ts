import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '@/api/problem'
import { sharedListsApi } from '@/api/sharing'
import { plugins } from '@/views/__tests__/testing'
import SharedItemView from '../SharedItemView.vue'
import SharedListsView from '../SharedListsView.vue'
import SharedListView from '../SharedListView.vue'
import { giverItem, giverList } from './fixtures'

vi.mock('@/api/sharing', () => ({
  sharedListsApi: {
    list: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    get: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
  },
}))

beforeEach(() => {
  vi.mocked(sharedListsApi.list).mockReset()
  vi.mocked(sharedListsApi.get).mockReset()
})

describe('SharedListsView', () => {
  it('groups the lists by person and names the circles', async () => {
    const list = {
      id: 5,
      name: 'Urodziny Ani',
      occasion: 'BIRTHDAY' as const,
      occasionLabel: null,
      occasionDate: null,
      itemCount: 8,
    }
    vi.mocked(sharedListsApi.list).mockResolvedValue({
      owners: [
        { displayName: 'Ania Nowak', circles: ['Rodzina'], lists: [list] },
        { displayName: 'Krystyna', circles: ['Wnuki', 'Dom'], lists: [{ ...list, id: 6 }] },
      ],
    })

    const wrapper = mount(SharedListsView, { global: { plugins: plugins() } })
    await flushPromises()

    const owners = wrapper.findAll('[data-testid="shared-owner"]')
    expect(owners[0]!.text()).toContain('krąg „Rodzina”')
    expect(owners[0]!.text()).toContain('8 rzeczy')
    expect(owners[1]!.text()).toContain('kręgi: Wnuki, Dom')
    expect(wrapper.get('[data-testid="shared-list"]').attributes('href')).toBe('/shared/lists/5')
  })

  it('explains the empty state', async () => {
    vi.mocked(sharedListsApi.list).mockResolvedValue({ owners: [] })
    const wrapper = mount(SharedListsView, { global: { plugins: plugins() } })
    await flushPromises()
    expect(wrapper.get('[data-testid="shared-empty"]').text()).toContain(
      'Nikt jeszcze nie udostępnił Ci listy',
    )
  })
})

describe('SharedListView', () => {
  const mountList = async () => {
    const wrapper = mount(SharedListView, { props: { id: 5 }, global: { plugins: plugins() } })
    await flushPromises()
    return wrapper
  }

  it('shows whose list it is and its items', async () => {
    vi.mocked(sharedListsApi.get).mockResolvedValue(giverList())

    const wrapper = await mountList()

    expect(wrapper.text()).toContain('Lista osoby: Ania Nowak')
    const card = wrapper.get('[data-testid="gift-card"]')
    expect(card.text()).toContain('Puzzle')
    expect(card.text()).toContain('Dostępne')
    expect(card.get('a[target="_blank"]').attributes('rel')).toContain('noopener')
    expect(wrapper.find('[data-testid="filter-available"]').exists()).toBe(false)
  })

  it('shows reservation states and filters the available items', async () => {
    vi.mocked(sharedListsApi.get).mockResolvedValue(
      giverList({
        items: [
          giverItem(),
          giverItem({ id: 2, name: 'Kubek', reservation: { status: 'RESERVED', dueAt: null } }),
          giverItem({
            id: 3,
            name: 'Lampka',
            reservation: { status: 'RESERVED_BY_YOU', dueAt: '2027-03-14T12:00:00Z' },
          }),
        ],
      }),
    )

    const wrapper = await mountList()

    const states = wrapper.findAll('[data-testid="reservation-status"]').map((s) => s.text())
    expect(states[1]).toBe('Zarezerwowane')
    expect(states[2]).toContain('Zarezerwowane przez Ciebie')
    expect(states[2]).toContain('14.03.2027')
    await wrapper.get('[data-testid="filter-available"]').trigger('click')
    expect(wrapper.findAll('[data-testid="gift-card"]')).toHaveLength(1)
  })

  it('says when the list is no longer shared', async () => {
    vi.mocked(sharedListsApi.get).mockRejectedValue(
      new ApiError({ status: 404, code: 'WISHLIST_NOT_FOUND' }),
    )
    const wrapper = await mountList()
    expect(wrapper.get('[data-testid="shared-unavailable"]').text()).toContain(
      'nie jest już dla Ciebie dostępna',
    )
  })
})

describe('SharedItemView', () => {
  it('shows the full description, or that the item is gone', async () => {
    vi.mocked(sharedListsApi.get).mockResolvedValue(giverList())
    const wrapper = mount(SharedItemView, {
      props: { id: 5, itemId: 1 },
      global: { plugins: plugins() },
    })
    await flushPromises()
    expect(wrapper.text()).toContain('Najchętniej 1000 elementów')
    expect(wrapper.text()).toContain('Otwórz w sklep.example')

    await wrapper.setProps({ itemId: 99 })
    expect(wrapper.find('[data-testid="shared-item-gone"]').exists()).toBe(true)
  })

  it('never links to anything but http(s)', async () => {
    vi.mocked(sharedListsApi.get).mockResolvedValue(
      giverList({ items: [giverItem({ url: 'javascript:alert(1)' })] }),
    )
    const wrapper = mount(SharedItemView, {
      props: { id: 5, itemId: 1 },
      global: { plugins: plugins() },
    })
    await flushPromises()
    expect(wrapper.find('a[target="_blank"]').exists()).toBe(false)
  })
})
