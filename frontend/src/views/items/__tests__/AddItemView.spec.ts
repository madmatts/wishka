import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { itemsApi } from '@/api/items'
import { ApiError } from '@/api/problem'
import { plugins, testRouter } from '@/views/__tests__/testing'
import AddItemView from '../AddItemView.vue'
import { ownerItem, preview } from './fixtures'

vi.mock('@/api/items', () => ({
  itemsApi: {
    preview: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    create: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    uploadImage: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
  },
}))

async function mountAt(path: string, locale: 'pl' | 'en' = 'pl') {
  const router = testRouter()
  await router.push(path)
  const wrapper = mount(AddItemView, {
    global: { plugins: plugins(locale, router), stubs: { teleport: true } },
  })
  await flushPromises()
  return { wrapper, router }
}

describe('AddItemView', () => {
  beforeEach(() => {
    vi.mocked(itemsApi.preview).mockReset()
    vi.mocked(itemsApi.create).mockReset()
  })

  it('pre-fills the form from a shared link and saves the item', async () => {
    vi.mocked(itemsApi.preview).mockResolvedValue(preview())
    vi.mocked(itemsApi.create).mockResolvedValue(ownerItem())

    const { wrapper, router } = await mountAt(
      '/items/new?url=https://www.mediaexpert.pl/agd-male/ekspres',
    )

    expect(itemsApi.preview).toHaveBeenCalledWith(
      'https://www.mediaexpert.pl/agd-male/ekspres',
      expect.any(AbortSignal),
    )
    expect(wrapper.get('[data-testid="outcome-banner"]').text()).toContain('Mamy wszystkie dane')
    expect((wrapper.get('#add-name').element as HTMLTextAreaElement).value).toBe('Ekspres do kawy')
    expect((wrapper.get('#add-price').element as HTMLInputElement).value.replace(/\s/g, ' ')).toBe(
      '1299,00',
    )

    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(itemsApi.create).toHaveBeenCalledWith({
      name: 'Ekspres do kawy',
      url: 'https://www.mediaexpert.pl/agd-male/ekspres',
      imageId: '0b6c3a1e-1111-4222-8333-444455556666',
      description: 'Automatyczny ekspres.',
      price: 1299,
      currency: 'PLN',
      priority: 'MUST_HAVE',
      note: null,
    })
    expect(router.currentRoute.value.name).toBe('items')
  })

  it('keeps the link and asks for manual data when the shop blocks us', async () => {
    vi.mocked(itemsApi.preview).mockResolvedValue(
      preview({
        outcome: 'BLOCKED',
        url: 'https://allegro.pl/oferta/x-1',
        name: null,
        price: null,
        description: null,
        imageId: null,
        imageUrl: null,
      }),
    )

    const { wrapper } = await mountAt('/items/new?url=https://allegro.pl/oferta/x-1')

    expect(wrapper.text()).toContain('Ten sklep nie pozwala na automatyczne pobieranie')
    expect((wrapper.get('#add-url').element as HTMLInputElement).value).toBe(
      'https://allegro.pl/oferta/x-1',
    )
    expect(wrapper.text()).toContain('Dodaj zdjęcie')
  })

  it('marks missing fields for partial data', async () => {
    vi.mocked(itemsApi.preview).mockResolvedValue(
      preview({ outcome: 'PARTIAL', price: null, missing: ['PRICE'] }),
    )

    const { wrapper } = await mountAt('/items/new?url=https://shop.example/p')

    expect(wrapper.text()).toContain('Mamy część danych')
    expect(wrapper.get('label[for="add-price"]').text()).toContain('Uzupełnij')
  })

  it('refuses links that are not http(s) without asking the server', async () => {
    const { wrapper } = await mountAt('/items/new')

    await wrapper.get('#add-url').setValue('javascript:alert(1)')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.text()).toContain('Tego linku nie możemy otworzyć')
    expect(wrapper.text()).toContain('Co działa?')
    expect(itemsApi.preview).not.toHaveBeenCalled()
  })

  it('shows the server refusal for internal addresses', async () => {
    vi.mocked(itemsApi.preview).mockRejectedValue(
      new ApiError({ status: 400, code: 'URL_NOT_ALLOWED' }),
    )

    const { wrapper } = await mountAt('/items/new?url=http://169.254.169.254/', 'en')

    expect(wrapper.get('#add-url').attributes('aria-invalid')).toBe('true')
    expect(wrapper.text()).toContain("We can't open this link")
  })

  it('validates the price before saving a manual item', async () => {
    const { wrapper } = await mountAt('/items/new?manual=1')

    await wrapper.get('#add-name').setValue('Sweter')
    await wrapper.get('#add-price').setValue('dużo')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.text()).toContain('Wpisz cenę, np. 49,99.')
    expect(itemsApi.create).not.toHaveBeenCalled()
  })

  it('explains the 5-item limit for unconfirmed accounts', async () => {
    vi.mocked(itemsApi.create).mockRejectedValue(
      new ApiError({ status: 403, code: 'ITEM_LIMIT_REACHED', params: { max: 5 } }),
    )
    const { wrapper } = await mountAt('/items/new?manual=1')
    const { useAuthStore } = await import('@/stores/auth')
    useAuthStore().user = {
      id: 1,
      email: 'ania@example.com',
      displayName: 'Ania',
      locale: 'pl',
      emailVerified: false,
      hasPassword: true,
      linkedLogins: [],
      earlyAccess: true,
    }

    await wrapper.get('#add-name').setValue('Szósta rzecz')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.text()).toContain('Masz już 5 rzeczy')
  })
})
