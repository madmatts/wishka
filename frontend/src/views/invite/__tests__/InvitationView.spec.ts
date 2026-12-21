import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { invitationsApi } from '@/api/circles'
import { ApiError } from '@/api/problem'
import { useAuthStore } from '@/stores/auth'
import type { InvitationView as View, Me } from '@/types/api'
import { plugins, testRouter } from '@/views/__tests__/testing'
import InvitationView from '../InvitationView.vue'

vi.mock('@/api/circles', () => ({
  invitationsApi: {
    view: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    accept: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    decline: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
  },
}))

const TOKEN = 'abcdefghijklmnopqrstuvwxyz012345'

function view(overrides: Partial<View> = {}): View {
  return {
    circleName: 'Rodzina',
    inviterName: 'Anna',
    invitedEmail: null,
    invitedEmailHint: 'ta***@example.com',
    status: 'PENDING',
    expiresAt: '2026-12-27T10:00:00Z',
    viewer: null,
    ...overrides,
  }
}

function me(overrides: Partial<Me> = {}): Me {
  return {
    id: 5,
    email: 'tata.firma@example.com',
    displayName: 'Tadeusz',
    locale: 'pl',
    emailVerified: true,
    hasPassword: true,
    linkedLogins: [],
    earlyAccess: false,
    ...overrides,
  }
}

async function mountView(user?: Me) {
  const router = testRouter()
  await router.push(`/invite/${TOKEN}`)
  const installed = plugins('pl', router)
  useAuthStore().$patch(
    user ? { user, status: 'authenticated' } : { user: null, status: 'anonymous' },
  )
  const wrapper = mount(InvitationView, {
    props: { token: TOKEN },
    global: { plugins: installed },
  })
  await flushPromises()
  return { wrapper, router }
}

describe('InvitationView', () => {
  beforeEach(() => {
    vi.mocked(invitationsApi.view).mockReset()
    vi.mocked(invitationsApi.accept).mockReset()
  })

  it('offers to register (back here after verifying) or log in when logged out, with a masked address', async () => {
    vi.mocked(invitationsApi.view).mockResolvedValue(view())

    const { wrapper } = await mountView()

    expect(wrapper.text()).toContain('Anna zaprasza Cię do kręgu Rodzina')
    expect(wrapper.text()).toContain('Zaproszenie wysłano na ta***@example.com')
    const register = wrapper.get('[data-testid="invite-register"]').attributes('href')!
    expect(decodeURIComponent(register)).toContain(`redirect=/invite/${TOKEN}`)
    expect(decodeURIComponent(register)).not.toContain('email=')
  })

  it('joins with the logged-in account and shows where the lists are', async () => {
    vi.mocked(invitationsApi.view).mockResolvedValue(
      view({ viewer: { ownCircle: false, alreadyMember: false, claimedByYou: false } }),
    )
    vi.mocked(invitationsApi.accept).mockResolvedValue({
      circleId: 1,
      circleName: 'Rodzina',
      ownerName: 'Anna',
      pendingVerification: false,
    })

    const { wrapper } = await mountView(me())
    expect(wrapper.text()).toContain('Dołączysz jako Tadeusz')
    await wrapper.get('[data-testid="invite-accept"]').trigger('click')
    await flushPromises()

    expect(invitationsApi.accept).toHaveBeenCalledWith(TOKEN)
    expect(wrapper.text()).toContain('Jesteś w kręgu Rodzina')
  })

  it('lets an unverified account hold the invitation until the email is confirmed (D-45)', async () => {
    vi.mocked(invitationsApi.view).mockResolvedValue(
      view({
        invitedEmail: 'tata@example.com',
        viewer: { ownCircle: false, alreadyMember: false, claimedByYou: false },
      }),
    )
    vi.mocked(invitationsApi.accept).mockResolvedValue({
      circleId: 1,
      circleName: 'Rodzina',
      ownerName: 'Anna',
      pendingVerification: true,
    })

    const { wrapper } = await mountView(me({ emailVerified: false }))

    expect(wrapper.get('[data-testid="invite-unverified"]').text()).toContain(
      'Potwierdź adres e-mail, aby zostać członkiem',
    )
    const join = wrapper.get('[data-testid="invite-accept"]')
    expect(join.attributes('disabled')).toBeUndefined()
    await join.trigger('click')
    await flushPromises()

    const claimed = wrapper.get('[data-testid="invite-claimed"]').text()
    expect(claimed).toContain('Prawie gotowe')
    expect(claimed).toContain('tata.firma@example.com')
    expect(wrapper.text()).not.toContain('Jesteś w kręgu')
  })

  it('shows the waiting state again to the account that holds the invitation', async () => {
    vi.mocked(invitationsApi.view).mockResolvedValue(
      view({ viewer: { ownCircle: false, alreadyMember: false, claimedByYou: true } }),
    )

    const { wrapper } = await mountView(me({ emailVerified: false }))

    expect(wrapper.find('[data-testid="invite-claimed"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="invite-accept"]').exists()).toBe(false)
  })

  it('shows the expired, used, own-circle and unknown-link states', async () => {
    vi.mocked(invitationsApi.view).mockResolvedValueOnce(view({ status: 'EXPIRED' }))
    expect((await mountView()).wrapper.text()).toContain('To zaproszenie wygasło')

    vi.mocked(invitationsApi.view).mockResolvedValueOnce(view({ status: 'ACCEPTED' }))
    expect((await mountView()).wrapper.text()).toContain('To zaproszenie zostało już użyte')

    vi.mocked(invitationsApi.view).mockResolvedValueOnce(
      view({ viewer: { ownCircle: true, alreadyMember: false, claimedByYou: false } }),
    )
    expect((await mountView(me())).wrapper.text()).toContain('To Twój własny krąg')

    vi.mocked(invitationsApi.view).mockRejectedValueOnce(
      new ApiError({ status: 404, code: 'INVITATION_INVALID' }),
    )
    expect((await mountView()).wrapper.text()).toContain('To zaproszenie nie działa')
  })

  it('switches to "used" when someone else accepted in the meantime', async () => {
    vi.mocked(invitationsApi.view).mockResolvedValue(
      view({ viewer: { ownCircle: false, alreadyMember: false, claimedByYou: false } }),
    )
    vi.mocked(invitationsApi.accept).mockRejectedValue(
      new ApiError({ status: 409, code: 'INVITATION_USED' }),
    )

    const { wrapper } = await mountView(me())
    await wrapper.get('[data-testid="invite-accept"]').trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('To zaproszenie zostało już użyte')
  })
})
