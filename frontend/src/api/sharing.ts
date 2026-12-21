import type { GiverList, GiverLists, LinkView } from '@/types/giver'
import { http } from './http'

/** Other people's lists shared with my circles (`/api/shared/lists`). */
export const sharedListsApi = {
  list: () => http.get<GiverLists>('/api/shared/lists'),
  get: (id: number) => http.get<GiverList>(`/api/shared/lists/${id}`),
}

/** A list opened through its public link; no login needed. */
export const publicListsApi = {
  view: (token: string) => http.get<LinkView>(`/api/public/lists/${encodeURIComponent(token)}`),
}
