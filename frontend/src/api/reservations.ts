import type { MyReservations, NewReservation } from '@/types/reservations'
import { http } from './http'

/** How the giver sees the list: through a circle, or through its public link. */
export type ListSource = { listId: number } | { token: string }

function itemPath(source: ListSource, itemId: number): string {
  const list =
    'token' in source
      ? `/api/lists/${encodeURIComponent(source.token)}`
      : `/api/shared/lists/${source.listId}`
  return `${list}/items/${itemId}`
}

export const reservationsApi = {
  /** @param dueDate ISO date until when I'll buy it */
  reserve: (source: ListSource, itemId: number, dueDate: string) =>
    http.post<NewReservation>(`${itemPath(source, itemId)}/reservation`, { dueDate }),
  /** "Ask the reserver": shares my name and email with them (D-7). */
  ask: (source: ListSource, itemId: number, message: string) =>
    http.post<void>(`${itemPath(source, itemId)}/conflict-request`, { message: message || null }),
  list: () => http.get<MyReservations>('/api/reservations'),
  markBought: (id: number) => http.post<void>(`/api/reservations/${id}/fulfilled`),
  changeDueDate: (id: number, dueDate: string) =>
    http.patch<void>(`/api/reservations/${id}`, { dueDate }),
  cancel: (id: number) => http.delete<void>(`/api/reservations/${id}`),
}
