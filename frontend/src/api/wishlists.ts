import type { ListShares, WishlistDetail, WishlistList, WishlistRequest } from '@/types/api'
import { http } from './http'

/** The owner's lists (`/api/me/wishlists`). */
export const wishlistsApi = {
  list: () => http.get<WishlistList>('/api/me/wishlists'),
  get: (id: number) => http.get<WishlistDetail>(`/api/me/wishlists/${id}`),
  create: (list: WishlistRequest) => http.post<WishlistDetail>('/api/me/wishlists', list),
  update: (id: number, list: WishlistRequest) =>
    http.put<WishlistDetail>(`/api/me/wishlists/${id}`, list),
  /** Deletes the list only; its items stay in "My items". */
  remove: (id: number) => http.delete<void>(`/api/me/wishlists/${id}`),
  /** Sets the visible items of the list, in this order (adds, removes and reorders in one call). */
  setItems: (id: number, itemIds: number[]) =>
    http.put<WishlistDetail>(`/api/me/wishlists/${id}/items`, { itemIds }),
  addItem: (id: number, itemId: number) =>
    http.post<WishlistDetail>(`/api/me/wishlists/${id}/items/${itemId}`),
  removeItem: (id: number, itemId: number) =>
    http.delete<WishlistDetail>(`/api/me/wishlists/${id}/items/${itemId}`),
  /** Creates the public link, or replaces it: the old link stops working. */
  createShareLink: (id: number) => http.post<WishlistDetail>(`/api/me/wishlists/${id}/share-link`),
  /** All my circles, each with whether it sees the list. */
  shares: (id: number) => http.get<ListShares>(`/api/me/wishlists/${id}/shares`),
  /** Makes these the circles that see the list; the others lose access at once. */
  setShares: (id: number, circleIds: number[]) =>
    http.put<ListShares>(`/api/me/wishlists/${id}/shares`, { circleIds }),
  revokeShareLink: (id: number) =>
    http.delete<WishlistDetail>(`/api/me/wishlists/${id}/share-link`),
}
