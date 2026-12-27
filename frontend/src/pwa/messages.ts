/** What the backend sends in a push (`WebPushChannel.Payload`). */
export interface PushPayload {
  title: string
  body: string
  path: string
  tag: string
}

/** What the service worker tells open pages. */
export type WorkerMessage = { type: 'notification-arrived' } | { type: 'open'; path: string }

/** Only pages of this app; anything else opens the notification center. */
export function safePath(path: unknown): string {
  return typeof path === 'string' && /^\/(?![/\\])/.test(path) ? path : '/notifications'
}
