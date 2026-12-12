import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { earlyAccessApi } from '@/api/earlyAccess'
import { ApiError } from '@/api/problem'
import EarlyAccessConfirmView from '../earlyaccess/EarlyAccessConfirmView.vue'
import EarlyAccessUnsubscribeView from '../earlyaccess/EarlyAccessUnsubscribeView.vue'
import EarlyAccessView from '../earlyaccess/EarlyAccessView.vue'
import { plugins, testRouter } from './testing'

vi.mock('@/api/earlyAccess', () => ({
  earlyAccessApi: {
    config: vi.fn<(...args: unknown[]) => Promise<unknown>>().mockResolvedValue({
      enabled: true,
      turnstileSiteKey: null,
      contactEmail: 'pomoc@wishka.pl',
    }),
    signUp: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    confirm: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    unsubscribe: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
  },
}))

async function fillAndSubmit(wrapper: ReturnType<typeof mount>, email: string, consent: boolean) {
  await wrapper.get('#early-access-email').setValue(email)
  await wrapper.get('[data-testid="early-access-consent"]').setValue(consent)
  await wrapper.get('form').trigger('submit')
  await flushPromises()
}

describe('EarlyAccessView', () => {
  beforeEach(() => {
    vi.mocked(earlyAccessApi.signUp).mockReset()
  })

  it('explains an incomplete address and a missing consent without calling the API', async () => {
    const wrapper = mount(EarlyAccessView, { global: { plugins: plugins() } })

    await fillAndSubmit(wrapper, 'krystyna.nowak@', false)

    expect(wrapper.text()).toContain('Wpisz pełny adres, np. jan@poczta.pl')
    expect(wrapper.text()).toContain('Zaznacz zgodę, żebyśmy mogli wysłać zaproszenie.')
    expect(earlyAccessApi.signUp).not.toHaveBeenCalled()
  })

  it('signs up in the page language and shows "check your inbox"', async () => {
    vi.mocked(earlyAccessApi.signUp).mockResolvedValue(undefined)
    const wrapper = mount(EarlyAccessView, { global: { plugins: plugins('en') } })

    await fillAndSubmit(wrapper, ' krystyna@example.com ', true)

    expect(earlyAccessApi.signUp).toHaveBeenCalledWith({
      email: 'krystyna@example.com',
      consent: true,
      locale: 'en',
      turnstileToken: '',
    })
    expect(wrapper.text()).toContain('Almost there — confirm your sign-up')
    expect(wrapper.text()).toContain('krystyna@example.com')
  })

  it('keeps the address and offers a retry when the server fails', async () => {
    vi.mocked(earlyAccessApi.signUp).mockRejectedValue(
      new ApiError({ status: 500, code: 'INTERNAL' }),
    )
    const wrapper = mount(EarlyAccessView, { global: { plugins: plugins() } })

    await fillAndSubmit(wrapper, 'krystyna@example.com', true)

    expect(wrapper.get('[data-testid="server-error"]').text()).toContain('Nie udało się zapisać')
    expect((wrapper.get('#early-access-email').element as HTMLInputElement).value).toBe(
      'krystyna@example.com',
    )
  })

  it('shows a failed bot check as a form error', async () => {
    vi.mocked(earlyAccessApi.signUp).mockRejectedValue(
      new ApiError({ status: 400, code: 'CAPTCHA_FAILED' }),
    )
    const wrapper = mount(EarlyAccessView, { global: { plugins: plugins() } })

    await fillAndSubmit(wrapper, 'krystyna@example.com', true)

    expect(wrapper.get('[data-testid="form-error"]').text()).toContain('nie jesteś robotem')
  })

  it('shows the app preview in a phone mockup hidden from assistive technology', () => {
    const wrapper = mount(EarlyAccessView, { global: { plugins: plugins() } })

    const preview = wrapper.get('[data-testid="app-preview"]')
    expect(preview.element.tagName).toBe('FIGURE')
    expect(preview.attributes('aria-hidden')).toBe('true')
    expect(preview.attributes('inert')).toBeDefined()
    expect(preview.get('figcaption').text()).toBe('Podgląd aplikacji')
    expect(preview.text()).toContain('Urodziny Ani')
    expect(preview.text()).toContain('14.03.2027 · 8 rzeczy')
    expect(preview.findAll('.gift-item')).toHaveLength(3)
  })

  it('shows sample gifts without brand names, each with a decorative photo', () => {
    const wrapper = mount(EarlyAccessView, { global: { plugins: plugins() } })

    const preview = wrapper.get('[data-testid="app-preview"]')
    expect(preview.text()).toContain('Czytnik e-booków 6 cali, 16 GB')
    expect(preview.text()).not.toMatch(/kindle|sony|trefl|paperwhite/i)
    const photos = preview.findAll('.gift-item img')
    expect(photos).toHaveLength(3)
    photos.forEach((photo) => expect(photo.attributes('alt')).toBe(''))
  })

  it('keeps the app preview next to "check your inbox"', async () => {
    vi.mocked(earlyAccessApi.signUp).mockResolvedValue(undefined)
    const wrapper = mount(EarlyAccessView, { global: { plugins: plugins('en') } })

    await fillAndSubmit(wrapper, 'krystyna@example.com', true)

    const preview = wrapper.get('[data-testid="app-preview"]')
    expect(preview.get('figcaption').text()).toBe('App preview')
    expect(preview.text()).toContain('3/14/2027 · 8 items')
  })
})

describe('EarlyAccessConfirmView', () => {
  async function mountWithToken() {
    const router = testRouter()
    router.addRoute({ path: '/early/confirm', component: EarlyAccessConfirmView })
    await router.push('/early/confirm?token=abc')
    const wrapper = mount(EarlyAccessConfirmView, { global: { plugins: plugins('pl', router) } })
    await flushPromises()
    return wrapper
  }

  it('confirms the sign-up from the link', async () => {
    vi.mocked(earlyAccessApi.confirm).mockResolvedValue(undefined)

    const wrapper = await mountWithToken()

    expect(earlyAccessApi.confirm).toHaveBeenCalledWith('abc')
    expect(wrapper.text()).toContain('Jesteś na liście')
  })

  it('offers a new sign-up when the link expired', async () => {
    vi.mocked(earlyAccessApi.confirm).mockRejectedValue(
      new ApiError({ status: 400, code: 'TOKEN_INVALID_OR_EXPIRED' }),
    )

    const wrapper = await mountWithToken()

    expect(wrapper.text()).toContain('Ten link już wygasł')
    expect(wrapper.text()).toContain('Zapisz się ponownie')
  })
})

describe('EarlyAccessUnsubscribeView', () => {
  it('unsubscribes from the link', async () => {
    vi.mocked(earlyAccessApi.unsubscribe).mockResolvedValue(undefined)
    const router = testRouter()
    router.addRoute({ path: '/early/unsubscribe', component: EarlyAccessUnsubscribeView })
    await router.push('/early/unsubscribe?token=xyz')

    const wrapper = mount(EarlyAccessUnsubscribeView, {
      global: { plugins: plugins('pl', router) },
    })
    await flushPromises()

    expect(earlyAccessApi.unsubscribe).toHaveBeenCalledWith('xyz')
    expect(wrapper.text()).toContain('Wypisaliśmy Cię')
  })
})
