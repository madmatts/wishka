import type { NotificationPage, NotificationPreference } from '@/types/notifications'
import { http } from './http'

export const notificationsApi = {
  list: (before?: number) =>
    http.get<NotificationPage>(`/api/notifications${before ? `?before=${before}` : ''}`),
  unreadCount: () => http.get<{ count: number }>('/api/notifications/unread-count'),
  markRead: (id: number) => http.post<void>(`/api/notifications/${id}/read`),
  markAllRead: () => http.post<void>('/api/notifications/read-all'),
  preferences: () =>
    http.get<{ preferences: NotificationPreference[] }>('/api/me/notification-preferences'),
  /** Changes only the given rows. */
  savePreferences: (preferences: NotificationPreference[]) =>
    http.put<{ preferences: NotificationPreference[] }>('/api/me/notification-preferences', {
      preferences,
    }),
}

export const pushApi = {
  /** `null`: this server has no push. */
  publicKey: () => http.get<{ publicKey: string | null }>('/api/push/vapid-public-key'),
  subscribe: (subscription: PushSubscriptionJSON) =>
    http.post<void>('/api/push/subscriptions', {
      endpoint: subscription.endpoint,
      keys: subscription.keys,
    }),
  unsubscribe: (endpoint: string) =>
    http.request<void>('DELETE', '/api/push/subscriptions', { endpoint }),
}
