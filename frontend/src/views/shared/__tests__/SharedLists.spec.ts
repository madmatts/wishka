import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '@/api/problem'
import { reservationsApi } from '@/api/reservations'
import { sharedListsApi } from '@/api/sharing'
import { plugins } from '@/views/__tests__/testing'
import SharedItemView from '../SharedItemView.vue'
import SharedListsView from '../SharedListsView.vue'
import SharedListView from '../SharedListView.vue'
import { group, myReservations } from '@/views/reservations/__tests__/fixtures'
import { useToastStore } from '@/stores/toast'
import { giverItem, giverList } from './fixtures'

vi.mock('@/api/sharing', () => ({
  sharedListsApi: {
    list: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    get: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
  },
}))

vi.mock('@/api/reservations', () => ({
  reservationsApi: {
    list: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    reserve: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    ask: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    cancel: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
  },
}))

beforeEach(() => {
  vi.mocked(reservationsApi.list).mockReset().mockResolvedValue(myReservations())
  vi.mocked(reservationsApi.reserve).mockReset()
  vi.mocked(reservationsApi.ask).mockReset()
  vi.mocked(reservationsApi.cancel).mockReset().mockResolvedValue()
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

  it('links to my reservations when there are any', async () => {
    vi.mocked(sharedListsApi.list).mockResolvedValue({ owners: [] })
    vi.mocked(reservationsApi.list).mockResolvedValue(myReservations({ active: [group()] }))
    const wrapper = mount(SharedListsView, { global: { plugins: plugins() } })
    await flushPromises()
    const card = wrapper.get('[data-testid="my-reservations"]')
    expect(card.text()).toContain('1 aktywna · kupisz do 14.03.2099')
    expect(card.attributes('href')).toBe('/reservations')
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
    const wrapper = mount(SharedListView, {
      props: { id: 5 },
      global: { plugins: plugins(), stubs: { teleport: true } },
    })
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

  it('reserves until the occasion by default, and can undo it', async () => {
    vi.mocked(sharedListsApi.get).mockResolvedValue(giverList({ occasionDate: '2099-03-14' }))
    vi.mocked(reservationsApi.reserve).mockResolvedValue({ id: 7, dueAt: '2099-03-14T12:00:00Z' })
    const wrapper = await mountList()

    await wrapper.get('[data-testid="reserve"]').trigger('click')
    const dialog = wrapper.get('[role="dialog"]')
    expect(dialog.text()).toContain('Na okazję · 14.03')
    expect(dialog.text()).toContain('Ania Nowak się nie dowie')
    await dialog.get('form').trigger('submit')
    await flushPromises()

    expect(reservationsApi.reserve).toHaveBeenCalledWith({ listId: 5 }, 1, '2099-03-14')
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false)
    expect(sharedListsApi.get).toHaveBeenCalledTimes(2)
    const toast = useToastStore().toasts[0]!
    expect(toast.params).toEqual({ date: '14.03.2099' })
    toast.action!.run()
    await flushPromises()
    expect(reservationsApi.cancel).toHaveBeenCalledWith(7)
  })

  it('refuses a date after the occasion', async () => {
    vi.mocked(sharedListsApi.get).mockResolvedValue(giverList({ occasionDate: '2099-03-14' }))
    const wrapper = await mountList()
    await wrapper.get('[data-testid="reserve"]').trigger('click')
    await wrapper.get('#due-date').setValue('2099-03-15')
    await wrapper.get('[role="dialog"] form').trigger('submit')
    expect(wrapper.get('[role="alert"]').text()).toContain('14.03.2099')
    expect(reservationsApi.reserve).not.toHaveBeenCalled()
  })

  it('offers to ask the reserver when someone was faster', async () => {
    vi.mocked(sharedListsApi.get).mockResolvedValue(giverList())
    vi.mocked(reservationsApi.reserve).mockRejectedValue(
      new ApiError({ status: 409, code: 'RESERVATION_TAKEN' }),
    )
    vi.mocked(reservationsApi.ask).mockResolvedValue()
    const wrapper = await mountList()

    await wrapper.get('[data-testid="reserve"]').trigger('click')
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await flushPromises()
    expect(wrapper.get('[role="dialog"]').text()).toContain('Ktoś był szybszy')
    expect(sharedListsApi.get).toHaveBeenCalledTimes(2)

    await wrapper.get('[role="dialog"] .btn-primary').trigger('click')
    expect(wrapper.get('[role="note"]').text()).toContain('Twoje imię i e-mail zostaną przekazane')
    await wrapper.get('#ask-message').setValue(' Kupimy razem? ')
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await flushPromises()
    expect(reservationsApi.ask).toHaveBeenCalledWith({ listId: 5 }, 1, 'Kupimy razem?')
    expect(wrapper.get('[role="dialog"]').text()).toContain('Wiadomość wysłana')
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
