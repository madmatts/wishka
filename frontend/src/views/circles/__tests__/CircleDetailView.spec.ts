import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { circlesApi } from '@/api/circles'
import { ApiError } from '@/api/problem'
import { plugins, testRouter } from '@/views/__tests__/testing'
import CircleDetailView from '../CircleDetailView.vue'
import { circleDetail } from './fixtures'

vi.mock('@/api/circles', () => ({
  circlesApi: {
    get: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    invite: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    resendInvitation: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    revokeInvitation: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    removeMember: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    rename: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    remove: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
  },
}))

async function mountView() {
  const router = testRouter()
  await router.push('/circles/1')
  const wrapper = mount(CircleDetailView, {
    props: { id: 1 },
    attachTo: document.body,
    global: { plugins: plugins('pl', router), stubs: { teleport: true } },
  })
  await flushPromises()
  return { wrapper, router }
}

describe('CircleDetailView', () => {
  beforeEach(() => {
    vi.mocked(circlesApi.get).mockReset().mockResolvedValue(circleDetail())
    vi.mocked(circlesApi.invite).mockReset()
  })

  it('shows members with "invited x, joined as y" and pending and expired invitations', async () => {
    const { wrapper } = await mountView()

    expect(wrapper.get('[data-testid="circle-summary"]').text()).toBe('2 członków · 1 zaproszenie')
    const members = wrapper.findAll('[data-testid="member-row"]')
    expect(members).toHaveLength(2)
    expect(members[0]!.find('[data-testid="joined-as"]').exists()).toBe(false)
    expect(members[1]!.get('[data-testid="joined-as"]').text()).toBe(
      'zaproszono: tata@example.com · dołączył(a) jako: Tadeusz (tata.firma@example.com)',
    )
    const invitations = wrapper.findAll('[data-testid="invitation-row"]')
    expect(invitations[0]!.text()).toContain('wygasa za 5 dni')
    expect(invitations[0]!.get('[data-testid="invitation-awaiting"]').text()).toBe(
      'czeka na potwierdzenie konta: Wujek Staszek',
    )
    expect(invitations[1]!.text()).toContain('Wygasło')
    expect(invitations[1]!.find('[data-testid="invitation-awaiting"]').exists()).toBe(false)
    expect(wrapper.html().toLowerCase()).not.toMatch(/rezerwacj(a|e|i) .*(tadeusz|krystyna)/)
  })

  it('sends invitations to the addresses entered as chips', async () => {
    vi.mocked(circlesApi.invite).mockResolvedValue(circleDetail())
    const { wrapper } = await mountView()

    await wrapper
      .findAll('button')
      .find((b) => b.text() === 'Zaproś osoby')!
      .trigger('click')
    const input = wrapper.get('#invite-emails')
    await input.setValue('tata@onet.pl, babcia@wp.pl')
    await input.trigger('keydown', { key: 'Enter' })
    expect(wrapper.findAll('[data-testid="invite-chip"]')).toHaveLength(2)

    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(circlesApi.invite).toHaveBeenCalledWith(1, ['tata@onet.pl', 'babcia@wp.pl'])
  })

  it('blocks an incomplete address and shows a refused member on the field', async () => {
    vi.mocked(circlesApi.invite).mockRejectedValue(
      new ApiError({ status: 409, code: 'ALREADY_MEMBER', params: { email: 'tata@onet.pl' } }),
    )
    const { wrapper } = await mountView()
    await wrapper
      .findAll('button')
      .find((b) => b.text() === 'Zaproś osoby')!
      .trigger('click')

    const input = wrapper.get('#invite-emails')
    await input.setValue('babcia@')
    await input.trigger('keydown', { key: 'Enter' })
    await wrapper.get('form').trigger('submit')
    expect(wrapper.text()).toContain('„babcia@” to niepełny adres')
    expect(circlesApi.invite).not.toHaveBeenCalled()

    await wrapper.get('[data-testid="invite-chip"] button').trigger('click')
    await input.setValue('tata@onet.pl')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.text()).toContain('tata@onet.pl już należy do tego kręgu')
  })
})
