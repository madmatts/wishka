import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { circlesApi, memberCirclesApi } from '@/api/circles'
import { plugins, testRouter } from '@/views/__tests__/testing'
import CirclesView from '../CirclesView.vue'
import { circleSummary } from './fixtures'

vi.mock('@/api/circles', () => ({
  circlesApi: {
    list: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    create: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
  },
  memberCirclesApi: {
    list: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    leave: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
  },
}))

async function mountView(path = '/circles') {
  const router = testRouter()
  await router.push(path)
  const wrapper = mount(CirclesView, {
    global: { plugins: plugins('pl', router), stubs: { teleport: true } },
  })
  await flushPromises()
  return { wrapper, router }
}

describe('CirclesView', () => {
  beforeEach(() => {
    vi.mocked(circlesApi.list).mockReset()
    vi.mocked(memberCirclesApi.list).mockReset()
  })

  it('shows my circles with the number of people and the 3 / 5 usage', async () => {
    vi.mocked(circlesApi.list).mockResolvedValue({
      circles: [
        circleSummary(),
        circleSummary({
          id: 2,
          name: 'Przyjaciele',
          memberCount: 4,
          memberPreview: ['Jan', 'Piotr'],
        }),
        circleSummary({ id: 3, name: 'Praca', memberCount: 1, memberPreview: ['Agata'] }),
      ],
      max: 5,
    })

    const { wrapper } = await mountView()

    const cards = wrapper.findAll('[data-testid="circle-card"]')
    expect(cards).toHaveLength(3)
    expect(cards[0]!.text()).toContain('Rodzina')
    expect(cards[0]!.text()).toContain('6 osób')
    expect(cards[0]!.text()).toContain('+3')
    expect(cards[1]!.text()).toContain('4 osoby')
    expect(cards[2]!.text()).toContain('1 osoba')
    expect(wrapper.get('[data-testid="circles-usage"]').text()).toBe('3 / 5')
    expect(wrapper.find('[data-testid="circles-limit"]').exists()).toBe(false)
  })

  it('explains the limit and disables "New circle" at 5 circles', async () => {
    vi.mocked(circlesApi.list).mockResolvedValue({
      circles: [1, 2, 3, 4, 5].map((id) => circleSummary({ id, name: `Krąg ${id}` })),
      max: 5,
    })

    const { wrapper } = await mountView()

    expect(wrapper.get('[data-testid="circles-limit"]').text()).toContain('Masz już 5 kręgów')
    const newButtons = wrapper.findAll('button').filter((b) => b.text().includes('Nowy krąg'))
    expect(newButtons.length).toBeGreaterThan(0)
    newButtons.forEach((button) => expect(button.attributes('disabled')).toBeDefined())
  })

  it('shows the empty state', async () => {
    vi.mocked(circlesApi.list).mockResolvedValue({ circles: [], max: 5 })
    const { wrapper } = await mountView()
    expect(wrapper.get('[data-testid="circles-empty"]').text()).toContain('Załóż pierwszy krąg')
  })

  it('lists the circles I am in, with the owner and other members by name', async () => {
    vi.mocked(memberCirclesApi.list).mockResolvedValue({
      circles: [
        {
          id: 7,
          name: 'Rodzina',
          owner: { displayName: 'Ania Nowak' },
          otherMembers: ['Tadeusz', 'Marta', 'Jan', 'Ola', 'Piotr'].map((displayName) => ({
            displayName,
          })),
          joinedAt: '2026-12-01T10:00:00Z',
        },
        {
          id: 8,
          name: 'Wnuki',
          owner: { displayName: 'Krystyna Nowak' },
          otherMembers: [{ displayName: 'Tomek' }],
          joinedAt: '2026-12-01T10:00:00Z',
        },
      ],
    })

    const { wrapper } = await mountView('/circles?tab=member')

    const cards = wrapper.findAll('[data-testid="member-circle"]')
    expect(cards[0]!.text()).toContain('Krąg osoby: Ania Nowak')
    expect(cards[0]!.text()).toContain('Inni członkowie: Tadeusz, Marta i 3 inne osoby')
    expect(cards[1]!.text()).toContain('Inni członkowie: Tomek')
    expect(circlesApi.list).not.toHaveBeenCalled()
  })

  it('shows the empty state of "Circles I\'m in"', async () => {
    vi.mocked(memberCirclesApi.list).mockResolvedValue({ circles: [] })
    const { wrapper } = await mountView('/circles?tab=member')
    expect(wrapper.get('[data-testid="member-empty"]').text()).toContain(
      'Nie należysz jeszcze do żadnego kręgu',
    )
  })
})
