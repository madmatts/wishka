/** The notification center, preferences and push (Phase 7). Mirrors `pl.wishka.notification.web`. */

/** Everything the user can switch on and off; account emails aren't here. */
export type NotificationType =
  | 'CIRCLE_INVITATION_RECEIVED'
  | 'CIRCLE_INVITATION_ACCEPTED'
  | 'SHARED_LIST_ITEM_ADDED'
  | 'LIST_SHARED'
  | 'RESERVATION_CONFIRMED'
  | 'RESERVATION_CANCELLED'
  | 'RESERVATION_DUE_SOON'
  | 'RESERVATION_EXPIRED'
  | 'RESERVATION_CONFLICT_REQUEST'
  | 'RESERVED_ITEM_CHANGED'
  | 'RESERVED_ITEM_BOUGHT'
  | 'RESERVED_ITEM_DELETED'
  | 'RESERVED_LIST_GONE'

export interface InAppNotification {
  id: number
  /** A string, not NotificationType: an open tab may be older than the server. */
  type: string
  params: Record<string, string>
  /** Page of the app it opens, e.g. `/reservations`. */
  path: string
  read: boolean
  createdAt: string
}

export interface NotificationPage {
  notifications: InAppNotification[]
  /** Pass as `before` to get older ones; null at the end. */
  nextBefore: number | null
  unreadCount: number
}

export interface NotificationPreference {
  type: NotificationType
  email: boolean
  inApp: boolean
  push: boolean
}

export type NotificationChannel = 'email' | 'inApp' | 'push'
