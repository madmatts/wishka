import type { ItemPriority, Occasion, WishlistDetail } from './api'

/**
 * Other people's lists: what a circle member (`/api/shared/lists`) or a link visitor (`/api/public/lists`) sees. Kept
 * apart from the owner types: owner components must not import this file (golden rule 1, enforced by ESLint).
 */

export interface GiverLists {
  owners: GiverOwner[]
}

/** One person who shares lists with me. */
export interface GiverOwner {
  displayName: string
  /** Their circles I'm in that these lists come from. */
  circles: string[]
  lists: GiverListSummary[]
}

export interface GiverListSummary {
  id: number
  name: string
  occasion: Occasion | null
  occasionLabel: string | null
  occasionDate: string | null
  itemCount: number
}

export interface GiverList {
  id: number
  name: string
  ownerName: string
  occasion: Occasion | null
  occasionLabel: string | null
  occasionDate: string | null
  items: GiverItem[]
}

/** The parts of an item everybody but the owner sees. The owner's private note never leaves the backend. */
export interface GiftDetails {
  id: number
  name: string
  url: string | null
  imageUrl: string | null
  description: string | null
  price: number | null
  currency: string
  priority: ItemPriority
}

export type ReservationStatus = 'AVAILABLE' | 'RESERVED' | 'RESERVED_BY_YOU'

export interface GiverItem extends GiftDetails {
  /** Never says who reserved it, only whether it was you (D-7). `dueAt` only for `RESERVED_BY_YOU`. */
  reservation: { status: ReservationStatus; dueAt: string | null }
}

export interface PublicItem extends GiftDetails {
  reserved: boolean
  /** Only ever for a logged-in visitor. */
  reservedByYou: boolean
}

export interface PublicList {
  viewerIsOwner: false
  name: string
  ownerName: string
  occasion: Occasion | null
  occasionLabel: string | null
  occasionDate: string | null
  items: PublicItem[]
}

/** The public link: the logged-in owner gets their own owner view instead (golden rule 1). */
export type LinkView = PublicList | { viewerIsOwner: true; list: WishlistDetail }
