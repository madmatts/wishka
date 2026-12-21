import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '@/api/problem'
import { publicListsApi } from '@/api/sharing'
import { useAuthStore } from '@/stores/auth'
import type { Me } from '@/types/api'
import { detail } from '@/views/lists/__tests__/fixtures'
import { plugins, testRouter } from '@/views/__tests__/testing'
import PublicListView from '../PublicListView.vue'
import { publicItem, publicList } from './fixtures'

vi.mock('@/api/sharing', () => ({
  publicListsApi: { view: vi.fn<(...args: unknown[]) => Promise<unknown>>() },
}))

const me: Me = {
  id: 1,
  email: 'tomek@example.com',
  displayName: 'Tomek',
  locale: 'pl',
  emailVerified: true,
  hasPassword: true,
  linkedLogins: [],
  earlyAccess: false,
}

async function mountView(user: Me | null = null) {
  const router = testRouter()
  await router.push('/l/abc')
  const installed = plugins('pl', router)
  const auth = useAuthStore()
  auth.user = user
  auth.status = user ? 'authenticated' : 'anonymous'
  const wrapper = mount(PublicListView, {
    props: { token: 'abc' },
    global: { plugins: installed, stubs: { teleport: true } },
  })
  await flushPromises()
  return { wrapper, router }
}

describe('PublicListView', () => {
  beforeEach(() => {
    localStorage.clear()
    vi.mocked(publicListsApi.view).mockReset()
  })

  it('asks a logged-out visitor once whether the list is theirs, before showing any item', async () => {
    vi.mocked(publicListsApi.view).mockResolvedValue(
      publicList({ items: [publicItem({ reserved: true })] }),
    )

    const { wrapper } = await mountView()

    expect(wrapper.text()).toContain('Czy to Twoja lista?')
    expect(wrapper.text()).not.toContain('Zarezerwowane')
    expect(wrapper.findAll('[data-testid="gift-card"]')).toHaveLength(0)
    await wrapper.get('[role="dialog"]').trigger('keydown', { key: 'Escape' })
    expect(wrapper.findAll('[data-testid="gift-card"]')).toHaveLength(0)

    await wrapper.get('[data-testid="not-my-list"]').trigger('click')
    expect(wrapper.get('[data-testid="gift-card"]').text()).toContain('Zarezerwowane')

    const again = await mountView()
    expect(again.wrapper.text()).not.toContain('Czy to Twoja lista?')
  })

  it('asks visitors without an account to create one, and brings them back here', async () => {
    localStorage.setItem('wishka.publicLinkAsked', '1')
    vi.mocked(publicListsApi.view).mockResolvedValue(publicList())

    const { wrapper } = await mountView()

    const register = wrapper.get('[data-testid="account-needed"] a')
    expect(register.text()).toBe('Załóż konto, żeby zarezerwować')
    expect(register.attributes('href')).toBe('/register?redirect=/l/abc')
    expect(wrapper.text()).toContain('konto w Wishka. Po')
    expect(wrapper.text()).not.toContain('Rezerwuję')
  })

  it('shows logged-in visitors the list straight away', async () => {
    vi.mocked(publicListsApi.view).mockResolvedValue(publicList())

    const { wrapper } = await mountView(me)

    expect(wrapper.findAll('[data-testid="gift-card"]')).toHaveLength(1)
    expect(wrapper.find('[data-testid="account-needed"]').exists()).toBe(false)
  })

  it('sends the owner to their own view of the list (golden rule 1)', async () => {
    vi.mocked(publicListsApi.view).mockResolvedValue({ viewerIsOwner: true, list: detail() })

    const { wrapper, router } = await mountView(me)

    expect(router.currentRoute.value.fullPath).toBe('/lists/7?from=link')
    expect(wrapper.findAll('[data-testid="gift-card"]')).toHaveLength(0)
  })

  it('says when the link no longer works', async () => {
    vi.mocked(publicListsApi.view).mockRejectedValue(
      new ApiError({ status: 404, code: 'WISHLIST_NOT_FOUND' }),
    )
    const { wrapper } = await mountView()
    expect(wrapper.get('[data-testid="public-invalid"]').text()).toContain(
      'Ten link już nie działa',
    )
  })

  it('lets only confirmed accounts reserve', async () => {
    vi.mocked(publicListsApi.view).mockResolvedValue(
      publicList({
        items: [publicItem(), publicItem({ id: 2, reserved: true, reservedByYou: true })],
      }),
    )
    localStorage.setItem('wishka.publicLinkAsked', '1')

    const anonymous = await mountView()
    expect(anonymous.wrapper.find('[data-testid="reserve"]').exists()).toBe(false)
    expect(anonymous.wrapper.find('[data-testid="account-needed"]').exists()).toBe(true)

    const unconfirmed = await mountView({ ...me, emailVerified: false })
    expect(unconfirmed.wrapper.find('[data-testid="reserve"]').exists()).toBe(false)
    expect(unconfirmed.wrapper.get('[data-testid="confirm-to-reserve"]').text()).toContain(
      'Potwierdź adres e-mail',
    )

    const confirmed = await mountView(me)
    expect(confirmed.wrapper.findAll('[data-testid="reserve"]')).toHaveLength(1)
    expect(confirmed.wrapper.get('[data-testid="manage"]').attributes('href')).toBe('/reservations')
  })
})
