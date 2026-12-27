import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { pushApi } from '@/api/notifications'
import { activeWorker, existingWorker } from '@/pwa/worker'
import { usePushStore } from '../push'

vi.mock('@/api/notifications', () => ({
  pushApi: {
    publicKey: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    subscribe: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    unsubscribe: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
  },
}))
vi.mock('@/pwa/worker', () => ({
  activeWorker: vi.fn<() => Promise<unknown>>(),
  existingWorker: vi.fn<() => Promise<unknown>>(),
}))

const IPHONE = 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) Safari/604.1'

/** A browser's push manager with at most one subscription. */
function fakeBrowser(permission: NotificationPermission, answer: NotificationPermission) {
  let current: object | null = null
  const unsubscribe = vi.fn<() => Promise<boolean>>(async () => {
    current = null
    return true
  })
  const subscribe = vi.fn<() => Promise<unknown>>(async () => {
    current = {
      endpoint: 'https://push.example/1',
      options: { applicationServerKey: null },
      toJSON: () => ({ endpoint: 'https://push.example/1', keys: { p256dh: 'p', auth: 'a' } }),
      unsubscribe,
    }
    return current
  })
  const notification = {
    permission,
    requestPermission: vi.fn<() => Promise<string>>(async () => {
      notification.permission = answer
      return answer
    }),
  }
  vi.stubGlobal('Notification', notification)
  vi.stubGlobal('PushManager', class {})
  const worker = {
    pushManager: { subscribe, getSubscription: async () => current },
  } as unknown as ServiceWorkerRegistration
  vi.mocked(activeWorker).mockResolvedValue(worker)
  vi.mocked(existingWorker).mockResolvedValue(worker)
  return { subscribe, unsubscribe, notification }
}

beforeEach(() => {
  setActivePinia(createPinia())
  localStorage.clear()
  vi.mocked(pushApi.publicKey).mockReset().mockResolvedValue({ publicKey: 'KEY' })
  vi.mocked(pushApi.subscribe).mockReset().mockResolvedValue()
  vi.mocked(pushApi.unsubscribe).mockReset().mockResolvedValue()
})
afterEach(() => {
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

describe('push store', () => {
  it('never asks for permission on its own', async () => {
    const { notification, subscribe } = fakeBrowser('default', 'granted')
    const push = usePushStore()
    await push.init()
    expect(push.state).toBe('off')
    expect(notification.requestPermission).not.toHaveBeenCalled()

    expect(await push.enable()).toBe('on')
    expect(subscribe).toHaveBeenCalledWith({ userVisibleOnly: true, applicationServerKey: 'KEY' })
    expect(pushApi.subscribe).toHaveBeenCalledTimes(1)
  })

  it('tells the server on the next start whose browser this is', async () => {
    const { subscribe } = fakeBrowser('default', 'granted')
    await usePushStore().enable()
    setActivePinia(createPinia())
    const push = usePushStore()
    await push.init()
    expect(push.state).toBe('on')
    expect(pushApi.subscribe).toHaveBeenCalledTimes(2)
    expect(subscribe).toHaveBeenCalledTimes(1)
  })

  it('leaves nothing behind for the next person after logout', async () => {
    const { unsubscribe } = fakeBrowser('default', 'granted')
    const push = usePushStore()
    await push.init()
    await push.enable()
    await push.disable()
    expect(unsubscribe).toHaveBeenCalledTimes(1)
    expect(pushApi.unsubscribe).toHaveBeenCalledWith('https://push.example/1')
    await push.init()
    expect(push.state).toBe('off')
  })

  it('logging out never waits for a worker that could not be installed', async () => {
    vi.mocked(activeWorker).mockReturnValue(new Promise(() => {}))
    vi.mocked(existingWorker).mockResolvedValue(undefined)
    await expect(usePushStore().disable()).resolves.toBeUndefined()
  })

  it('knows a refusal and a server without push', async () => {
    fakeBrowser('default', 'denied')
    const push = usePushStore()
    await push.init()
    expect(await push.enable()).toBe('blocked')

    setActivePinia(createPinia())
    vi.mocked(pushApi.publicKey).mockResolvedValue({ publicKey: null })
    const other = usePushStore()
    await other.init()
    expect(other.state).toBe('unavailable')
  })

  it('sends iPhone users to the home screen first', async () => {
    fakeBrowser('default', 'granted')
    vi.spyOn(navigator, 'userAgent', 'get').mockReturnValue(IPHONE)
    const push = usePushStore()
    await push.init()
    expect(push.state).toBe('needsInstall')
  })
})
