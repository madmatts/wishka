import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { notificationsApi } from '@/api/notifications'
import { useNotificationsStore } from '@/stores/notifications'
import type { InAppNotification } from '@/types/notifications'
import { plugins } from '@/views/__tests__/testing'
import NotificationsView from '../NotificationsView.vue'

vi.mock('@/api/notifications', () => ({
  notificationsApi: {
    list: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    markRead: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    markAllRead: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
  },
}))

let nextId = 100
function notification(
  type: string,
  params: Record<string, string>,
  overrides: Partial<InAppNotification> = {},
): InAppNotification {
  return {
    id: nextId--,
    type,
    params,
    path: '/reservations',
    read: false,
    createdAt: new Date().toISOString(),
    ...overrides,
  }
}

async function mountWith(
  notifications: InAppNotification[],
  { nextBefore = null as number | null, locale = 'pl' as 'pl' | 'en' } = {},
) {
  vi.mocked(notificationsApi.list).mockResolvedValue({
    notifications,
    nextBefore,
    unreadCount: notifications.filter(({ read }) => !read).length,
  })
  const wrapper = mount(NotificationsView, {
    global: { plugins: plugins(locale), stubs: { teleport: true } },
  })
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.mocked(notificationsApi.list).mockReset()
  vi.mocked(notificationsApi.markRead).mockReset().mockResolvedValue()
  vi.mocked(notificationsApi.markAllRead).mockReset().mockResolvedValue()
})

describe('NotificationsView', () => {
  it('explains the empty state', async () => {
    const wrapper = await mountWith([])
    expect(wrapper.get('[data-testid="notifications-empty"]').text()).toContain(
      'Wszystko przeczytane',
    )
  })

  it('writes each notification out in the reader’s language', async () => {
    const all = () => [
      notification('SHARED_LIST_ITEM_ADDED', {
        ownerName: 'Ania',
        listName: 'Urodziny',
        count: '2',
      }),
      notification('RESERVED_ITEM_CHANGED', {
        itemName: 'Puzzle',
        priceChanged: 'true',
        oldPrice: '199,00 zł',
        newPrice: '249,00 zł',
      }),
      notification('RESERVATION_CONFLICT_REQUEST', {
        askerName: 'Marta',
        askerEmail: 'marta@example.com',
        itemName: 'Kubek',
        listName: 'Urodziny',
        message: 'Kupimy razem?',
      }),
      notification('FROM_THE_FUTURE', { secret: 'x' }),
    ]
    const polish = (await mountWith(all())).findAll('[data-testid="notification"]')
    expect(polish[0]!.text()).toContain('Ania: 2 nowe rzeczy na liście Urodziny.')
    expect(polish[1]!.text()).toContain('Puzzle — cena 199,00 zł → 249,00 zł.')
    expect(polish[2]!.text()).toContain('Marta pyta o Twoją rezerwację: Kubek (Urodziny).')
    expect(polish[2]!.text()).toContain('Kupimy razem?')
    expect(polish[2]!.text()).toContain('marta@example.com')
    expect(polish[3]!.text()).toContain('Masz nowe powiadomienie.')

    const english = await mountWith(all(), { locale: 'en' })
    expect(english.text()).toContain('Ania: 2 new items on Urodziny.')
  })

  it('groups by day', async () => {
    const daysAgo = (days: number) => {
      const date = new Date()
      date.setDate(date.getDate() - days)
      return { createdAt: date.toISOString() }
    }
    const wrapper = await mountWith([
      notification('RESERVATION_CONFIRMED', { itemName: 'A' }, daysAgo(0)),
      notification('RESERVATION_CONFIRMED', { itemName: 'B' }, daysAgo(1)),
      notification('RESERVATION_CONFIRMED', { itemName: 'C' }, daysAgo(5)),
    ])
    expect(wrapper.findAll('h2').map((heading) => heading.text())).toEqual([
      'Dziś',
      'Wczoraj',
      'Wcześniej',
    ])
  })

  it('marks one as read when opened, then all', async () => {
    const first = notification('RESERVATION_CONFIRMED', { itemName: 'A' })
    const wrapper = await mountWith([
      first,
      notification('RESERVATION_EXPIRED', { itemName: 'B' }),
      notification('RESERVATION_CANCELLED', { itemName: 'C' }, { read: true }),
    ])
    const store = useNotificationsStore()
    expect(store.unread).toBe(2)

    const row = wrapper.findAll('[data-testid="notification"]')[0]!
    expect(row.attributes('href')).toBe('/reservations')
    await row.trigger('click')
    expect(notificationsApi.markRead).toHaveBeenCalledExactlyOnceWith(first.id)
    expect(store.unread).toBe(1)

    await wrapper.get('[data-testid="mark-all"]').trigger('click')
    await flushPromises()
    expect(store.unread).toBe(0)
    expect(wrapper.text()).not.toContain('Nieprzeczytane')
    expect(wrapper.find('[data-testid="mark-all"]').exists()).toBe(false)
  })

  it('loads older ones on demand', async () => {
    const wrapper = await mountWith([notification('RESERVATION_CONFIRMED', { itemName: 'A' })], {
      nextBefore: 7,
    })
    vi.mocked(notificationsApi.list).mockResolvedValue({
      notifications: [notification('RESERVATION_CONFIRMED', { itemName: 'Starsza' })],
      nextBefore: null,
      unreadCount: 2,
    })
    const older = () =>
      wrapper.findAll('button').find((button) => button.text() === 'Pokaż starsze')
    await older()!.trigger('click')
    await flushPromises()
    expect(notificationsApi.list).toHaveBeenLastCalledWith(7)
    expect(wrapper.text()).toContain('Starsza')
    expect(older()).toBeUndefined()
  })
})
