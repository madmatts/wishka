import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { notificationsApi } from '@/api/notifications'
import { ApiError } from '@/api/problem'
import type { NotificationPreference } from '@/types/notifications'
import { plugins } from '@/views/__tests__/testing'
import NotificationPreferencesView from '../NotificationPreferencesView.vue'

vi.mock('@/api/notifications', () => ({
  notificationsApi: {
    preferences: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    savePreferences: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
  },
}))

const row = (type: NotificationPreference['type']): NotificationPreference => ({
  type,
  email: true,
  inApp: true,
  push: true,
})

async function mountView() {
  const wrapper = mount(NotificationPreferencesView, { global: { plugins: plugins() } })
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.mocked(notificationsApi.preferences)
    .mockReset()
    .mockResolvedValue({ preferences: [row('RESERVATION_CONFIRMED'), row('RESERVATION_EXPIRED')] })
  vi.mocked(notificationsApi.savePreferences).mockReset().mockResolvedValue({ preferences: [] })
})

describe('NotificationPreferencesView', () => {
  it('saves a switch at once and says where the event still arrives', async () => {
    const wrapper = await mountView()
    expect(wrapper.text()).toContain('Rezerwacja potwierdzona')
    expect(wrapper.text()).toContain('E-mail, W aplikacji, Push')

    await wrapper.get('[data-testid="RESERVATION_CONFIRMED-email"]').trigger('change')
    await flushPromises()

    expect(notificationsApi.savePreferences).toHaveBeenCalledExactlyOnceWith([
      { ...row('RESERVATION_CONFIRMED'), email: false },
    ])
    expect(wrapper.text()).toContain('W aplikacji, Push')
  })

  it('puts the switch back when saving fails', async () => {
    vi.mocked(notificationsApi.savePreferences).mockRejectedValue(
      new ApiError({ status: 0, code: 'NETWORK_ERROR' }),
    )
    const wrapper = await mountView()
    const input = wrapper.get<HTMLInputElement>('[data-testid="RESERVATION_EXPIRED-push"]')
    input.element.checked = false
    await input.trigger('change')
    await flushPromises()
    expect(input.element.checked).toBe(true)
  })
})
