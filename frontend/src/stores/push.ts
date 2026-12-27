import { defineStore } from 'pinia'
import { ref } from 'vue'

import { pushApi } from '@/api/notifications'
import { isIos, isStandalone } from '@/pwa/device'
import { activeWorker, existingWorker } from '@/pwa/worker'

/**
 * - `unavailable`: this browser or server can't do push, so it isn't mentioned;
 * - `needsInstall`: iPhone in Safari, push works only from the home screen (CLAUDE.md §3);
 * - `blocked`: refused in the browser, only the user can change it there;
 * - `off` / `on`: for this browser.
 */
export type PushState = 'unknown' | 'unavailable' | 'needsInstall' | 'blocked' | 'off' | 'on'

/** This browser had push on; lets us restore a subscription the browser dropped. */
const ENABLED_KEY = 'wishka.push'

/** Push on this browser. The permission is asked for only in {@link enable}, called from a click. */
export const usePushStore = defineStore('push', () => {
  const state = ref<PushState>('unknown')
  let publicKey: string | null = null

  /** On app start and after login: finds out the state and tells the server whose browser this is now. */
  async function init(): Promise<void> {
    try {
      state.value = await detect()
    } catch {
      state.value = 'unavailable'
    }
  }

  async function detect(): Promise<PushState> {
    if (isIos() && !isStandalone()) {
      return (await loadKey()) ? 'needsInstall' : 'unavailable'
    }
    const registration = await activeWorker()
    if (!registration || !('PushManager' in window) || !('Notification' in window)) {
      return 'unavailable'
    }
    if (!(await loadKey())) {
      return 'unavailable'
    }
    if (Notification.permission === 'denied') {
      return 'blocked'
    }
    if (Notification.permission !== 'granted') {
      return 'off'
    }
    const existing = await registration.pushManager.getSubscription()
    if (!existing && localStorage.getItem(ENABLED_KEY) !== '1') {
      return 'off'
    }
    await subscribe(registration)
    return 'on'
  }

  /** Must run in a click handler. Throws only when the server or the push service fails. */
  async function enable(): Promise<PushState> {
    const permission = await Notification.requestPermission()
    if (permission !== 'granted') {
      state.value = permission === 'denied' ? 'blocked' : 'off'
      return state.value
    }
    const registration = await activeWorker()
    if (!registration) {
      state.value = 'unavailable'
      return state.value
    }
    await subscribe(registration)
    localStorage.setItem(ENABLED_KEY, '1')
    state.value = 'on'
    return state.value
  }

  /**
   * Also on logout, while the session still works: the next person on this device must not get this one's
   * notifications (they may be about gifts for them, golden rule 1).
   */
  async function disable(): Promise<void> {
    localStorage.removeItem(ENABLED_KEY)
    const subscription = await (await existingWorker())?.pushManager?.getSubscription()
    if (subscription) {
      await subscription.unsubscribe()
      await pushApi.unsubscribe(subscription.endpoint)
    }
    if (state.value === 'on') {
      state.value = 'off'
    }
  }

  async function subscribe(registration: ServiceWorkerRegistration): Promise<void> {
    let subscription = await registration.pushManager.getSubscription()
    if (subscription && !madeWith(subscription, publicKey)) {
      await subscription.unsubscribe()
      subscription = null
    }
    subscription ??= await registration.pushManager.subscribe({
      userVisibleOnly: true,
      applicationServerKey: publicKey,
    })
    await pushApi.subscribe(subscription.toJSON())
  }

  async function loadKey(): Promise<string | null> {
    publicKey ??= (await pushApi.publicKey()).publicKey
    return publicKey
  }

  return { state, init, enable, disable }
})

/** The server got new keys: a subscription made with the old ones no longer works. */
function madeWith(subscription: PushSubscription, publicKey: string | null): boolean {
  const key = subscription.options.applicationServerKey
  if (!key || !publicKey) {
    return true
  }
  const base64 = btoa(String.fromCharCode(...new Uint8Array(key)))
  return base64.replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '') === publicKey
}
