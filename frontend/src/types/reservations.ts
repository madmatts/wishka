import type { Occasion } from './api'

/**
 * My reservations of other people's items (`/api/reservations`). Kept apart from the owner types, like `./giver`
 * (golden rule 1, enforced by ESLint).
 */

export interface NewReservation {
  id: number
  dueAt: string
}

export interface MyReservations {
  activeCount: number
  active: ReservationGroup[]
  endedCount: number
  ended: ReservationGroup[]
}

/** Reservations for one person and list; `listName` is null once the list is deleted. */
export interface ReservationGroup {
  ownerName: string
  listName: string | null
  occasion: Occasion | null
  occasionLabel: string | null
  occasionDate: string | null
  reservations: MyReservation[]
}

export interface MyReservation {
  id: number
  itemName: string
  url: string | null
  imageUrl: string | null
  price: number | null
  currency: string
  status: 'CONFIRMED' | 'FULFILLED' | 'CANCELLED' | 'EXPIRED'
  /** ISO date; the reservation lasts until the end of that day. */
  dueDate: string
  cancellable: boolean
  ownerAction: 'BOUGHT' | 'DELETED' | null
  changes: ItemChanges | null
}

/** What the owner changed since I reserved it. */
export interface ItemChanges {
  previousName: string | null
  priceChanged: boolean
  previousPrice: number | null
  previousCurrency: string
  linkChanged: boolean
  descriptionChanged: boolean
}
