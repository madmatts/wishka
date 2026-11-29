import type {
  ItemList,
  ItemPreview,
  ItemRequest,
  ItemStatus,
  ItemView,
  OwnerItem,
  UploadedImage,
} from '@/types/api'
import { http } from './http'

/** The owner's item pool (`/api/me/items`). */
export const itemsApi = {
  list: (view: ItemView = 'ACTIVE') => http.get<ItemList>(`/api/me/items?view=${view}`),
  get: (id: number) => http.get<OwnerItem>(`/api/me/items/${id}`),
  create: (item: ItemRequest) => http.post<OwnerItem>('/api/me/items', item),
  update: (id: number, item: ItemRequest) => http.put<OwnerItem>(`/api/me/items/${id}`, item),
  setStatus: (id: number, status: ItemStatus) =>
    http.patch<OwnerItem>(`/api/me/items/${id}/status`, { status }),
  /** Soft delete: the item goes to the archive and can be restored. */
  remove: (id: number) => http.delete<OwnerItem>(`/api/me/items/${id}`),
  preview: (url: string, signal?: AbortSignal) =>
    http.post<ItemPreview>('/api/me/items/preview', { url }, { signal }),
  uploadImage: (file: File) => {
    const form = new FormData()
    form.append('file', file)
    return http.upload<UploadedImage>('/api/me/images', form)
  },
}
