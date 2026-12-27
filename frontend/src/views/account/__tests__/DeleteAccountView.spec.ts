import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { authApi } from '@/api/auth'
import { ApiError } from '@/api/problem'
import { useAuthStore } from '@/stores/auth'
import { useItemsStore } from '@/stores/items'
import type { Me } from '@/types/api'
import { plugins, testRouter } from '@/views/__tests__/testing'
import DeleteAccountView from '../DeleteAccountView.vue'

type Call = (...args: unknown[]) => Promise<unknown>

vi.mock('@/api/auth', () => ({
  GOOGLE_LOGIN_URL: '/oauth2/authorization/google',
  authApi: { reauthenticate: vi.fn<Call>(), deleteAccount: vi.fn<Call>() },
}))
vi.mock('@/api/items', () => ({
  itemsApi: {
    list: vi.fn<Call>().mockResolvedValue({ items: [], activeCount: 12, archiveCount: 2 }),
  },
}))
vi.mock('@/api/wishlists', () => ({
  wishlistsApi: { list: vi.fn<Call>().mockResolvedValue({ wishlists: [1, 2, 3] }) },
}))
vi.mock('@/api/circles', () => ({
  circlesApi: { list: vi.fn<Call>().mockRejectedValue(new Error()) },
}))
vi.mock('@/api/reservations', () => ({
  reservationsApi: { list: vi.fn<Call>().mockResolvedValue({ activeCount: 1 }) },
}))

const problem = (code: string, status = 400) => new ApiError({ status, code })
const google = { provider: 'GOOGLE', email: 'ania@gmail.test' }

async function open(user: Partial<Me> = {}, path = '/profile/delete') {
  const router = testRouter()
  await router.push(path)
  const all = plugins('pl', router)
  const auth = useAuthStore()
  auth.user = { email: 'ania@example.test', hasPassword: true, linkedLogins: [], ...user } as Me
  const wrapper = mount(DeleteAccountView, { global: { plugins: all }, attachTo: document.body })
  await flushPromises()
  return { wrapper, router, auth }
}

describe('DeleteAccountView', () => {
  beforeEach(() => {
    vi.mocked(authApi.reauthenticate).mockReset().mockResolvedValue(undefined)
    vi.mocked(authApi.deleteAccount).mockReset().mockResolvedValue(undefined)
  })

  it('goes through all three steps and forgets the user', async () => {
    const { wrapper, router, auth } = await open()
    useItemsStore().setCounts({ activeCount: 12, archiveCount: 2 })
    expect(wrapper.text()).toContain('14 rzeczy')
    expect(wrapper.text()).toContain('3 listy — linki przestaną działać')
    expect(wrapper.text(), 'could not be loaded').not.toContain('stracą dostęp')
    expect(wrapper.get('[data-testid="reservations-stay"]').text()).toContain('aktywne: 1')

    await wrapper.get('[data-testid="to-reauth"]').trigger('click')
    await flushPromises()
    expect(document.activeElement?.textContent).toBe('Potwierdź, że to Ty')
    expect(wrapper.find('.gbtn').exists()).toBe(false)
    await wrapper.get('#delete-password').setValue('kot-w-butach-27')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(authApi.reauthenticate).toHaveBeenCalledWith('kot-w-butach-27')

    const submit = wrapper.get('[data-testid="delete-account"]')
    await wrapper.get('#delete-word').setValue('usun')
    await wrapper.get('#delete-word').trigger('focusout')
    expect(wrapper.text()).toContain('Wpisz dokładnie: USUŃ')
    expect(submit.attributes('disabled')).toBeDefined()
    await wrapper.get('form').trigger('submit')
    expect(authApi.deleteAccount).not.toHaveBeenCalled()

    await wrapper.get('#delete-word').setValue('USUŃ')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(authApi.deleteAccount).toHaveBeenCalledOnce()
    expect(router.currentRoute.value.name).toBe('account-deleted')
    expect(auth.user).toBeNull()
    expect(useItemsStore().activeCount).toBeNull()
  })

  it('says when the password is wrong', async () => {
    vi.mocked(authApi.reauthenticate).mockRejectedValue(problem('CURRENT_PASSWORD_INVALID'))
    const { wrapper } = await open()
    await wrapper.get('[data-testid="to-reauth"]').trigger('click')
    await wrapper.get('#delete-password').setValue('zle')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(wrapper.text()).toContain('Hasło jest nieprawidłowe')
    expect(wrapper.find('#delete-word').exists()).toBe(false)
  })

  it('a Google account confirms with Google and comes back to the last step', async () => {
    const { wrapper } = await open({ hasPassword: false, linkedLogins: [google] } as Partial<Me>)
    await wrapper.get('[data-testid="to-reauth"]').trigger('click')
    expect(wrapper.find('#delete-password').exists()).toBe(false)
    const link = wrapper.get('.gbtn')
    expect(link.text()).toBe('Potwierdź przez Google')
    link.element.addEventListener('click', (event) => event.preventDefault())
    await link.trigger('click')
    expect(sessionStorage.getItem('wishka.oauthReturnTo')).toBe('/profile/delete?step=confirm')
  })

  it('asks again when the confirmation is too old or was skipped', async () => {
    vi.mocked(authApi.deleteAccount).mockRejectedValue(problem('REAUTHENTICATION_REQUIRED', 403))
    const { wrapper, auth } = await open({}, '/profile/delete?step=confirm')
    await wrapper.get('#delete-word').setValue('USUŃ')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(wrapper.text()).toContain('Minęło za dużo czasu')
    expect(wrapper.find('#delete-password').exists()).toBe(true)
    expect(auth.user).not.toBeNull()
  })
})
