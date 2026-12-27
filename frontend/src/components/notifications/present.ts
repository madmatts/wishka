import {
  Bell,
  CircleCheck,
  CircleX,
  Clock,
  Gift,
  Heart,
  MessageCircle,
  RefreshCw,
  Trash2,
  UserPlus,
  Users,
} from '@lucide/vue'
import type { Component } from 'vue'

import type { InAppNotification, NotificationType } from '@/types/notifications'

type Tone = 'primary' | 'accent' | 'info' | 'success' | 'warning' | 'neutral'

const LOOK: Record<NotificationType, { icon: Component; tone: Tone }> = {
  CIRCLE_INVITATION_RECEIVED: { icon: Users, tone: 'accent' },
  CIRCLE_INVITATION_ACCEPTED: { icon: UserPlus, tone: 'accent' },
  SHARED_LIST_ITEM_ADDED: { icon: Gift, tone: 'accent' },
  LIST_SHARED: { icon: Heart, tone: 'accent' },
  RESERVATION_CONFIRMED: { icon: CircleCheck, tone: 'success' },
  RESERVATION_CANCELLED: { icon: CircleX, tone: 'neutral' },
  RESERVATION_DUE_SOON: { icon: Clock, tone: 'warning' },
  RESERVATION_EXPIRED: { icon: Clock, tone: 'neutral' },
  RESERVATION_CONFLICT_REQUEST: { icon: MessageCircle, tone: 'primary' },
  RESERVED_ITEM_CHANGED: { icon: RefreshCw, tone: 'info' },
  RESERVED_ITEM_BOUGHT: { icon: Gift, tone: 'info' },
  RESERVED_ITEM_DELETED: { icon: Trash2, tone: 'info' },
  RESERVED_LIST_GONE: { icon: Trash2, tone: 'info' },
}

export const TONES: Record<Tone, string> = {
  primary: 'bg-primary-50 text-primary-700',
  accent: 'bg-accent-100 text-accent-800',
  info: 'bg-info-50 text-info-700',
  success: 'bg-success-50 text-success-700',
  warning: 'bg-warning-50 text-warning-700',
  neutral: 'bg-neutral-100 text-neutral-600',
}

/** Shown in bold: who it's about. */
export const ACTORS: readonly string[] = ['inviterName', 'memberName', 'ownerName', 'askerName']

export interface Presentation {
  icon: Component
  tone: Tone
  /** i18n key of the sentence, with `params` as named slots. */
  key: string
  params: Record<string, string>
  /** For plural forms. */
  count: number
}

function isKnown(type: string): type is NotificationType {
  return type in LOOK
}

/** How one notification looks and reads. A type this version doesn't know gets a neutral sentence. */
export function present({ type, params }: InAppNotification): Presentation {
  if (!isKnown(type)) {
    return { icon: Bell, tone: 'neutral', key: 'notifications.text.unknown', params: {}, count: 1 }
  }
  const { itemName, listName } = params
  return {
    ...LOOK[type],
    key: `notifications.text.${type}${variant(type, params)}`,
    params: {
      ...params,
      ...(itemName ? { item: listName ? `${itemName} (${listName})` : itemName } : {}),
    },
    count: Number(params.count ?? 1),
  }
}

function variant(type: NotificationType, params: Record<string, string>): string {
  if (type === 'RESERVED_ITEM_CHANGED') {
    if (params.priceChanged === 'true' && params.oldPrice && params.newPrice) {
      return '_PRICE'
    }
    if (params.newName) {
      return '_NAME'
    }
  }
  return ''
}
