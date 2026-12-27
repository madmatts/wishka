import type {
  AcceptedInvitation,
  InvitationView,
  MemberCircleList,
  OwnerCircleDetail,
  OwnerCircleList,
} from '@/types/api'
import { http } from './http'

/** The owner's circles (`/api/me/circles`). Owner view: no reservation data (golden rule 1). */
export const circlesApi = {
  list: () => http.get<OwnerCircleList>('/api/me/circles'),
  get: (id: number) => http.get<OwnerCircleDetail>(`/api/me/circles/${id}`),
  create: (name: string) => http.post<OwnerCircleDetail>('/api/me/circles', { name }),
  rename: (id: number, name: string) =>
    http.put<OwnerCircleDetail>(`/api/me/circles/${id}`, { name }),
  /** Members aren't notified (design P4). */
  remove: (id: number) => http.delete<void>(`/api/me/circles/${id}`),
  removeMember: (id: number, userId: number) =>
    http.delete<OwnerCircleDetail>(`/api/me/circles/${id}/members/${userId}`),
  invite: (id: number, emails: string[]) =>
    http.post<OwnerCircleDetail>(`/api/me/circles/${id}/invitations`, { emails }),
  resendInvitation: (id: number, invitationId: number) =>
    http.post<OwnerCircleDetail>(`/api/me/circles/${id}/invitations/${invitationId}/resend`),
  revokeInvitation: (id: number, invitationId: number) =>
    http.delete<OwnerCircleDetail>(`/api/me/circles/${id}/invitations/${invitationId}`),
}

/** Circles I'm a member of (`/api/shared/circles`). */
export const memberCirclesApi = {
  list: () => http.get<MemberCircleList>('/api/shared/circles'),
  leave: (id: number) => http.delete<void>(`/api/shared/circles/${id}/membership`),
}

/** What the invitation page does, whichever way it was opened. */
export interface InvitationAccess {
  view: () => Promise<InvitationView>
  accept: () => Promise<AcceptedInvitation>
  decline: () => Promise<void>
}

/** An invitation to my own confirmed address, opened from a notification. */
export function myInvitation(id: number): InvitationAccess {
  const path = `/api/invitations/mine/${id}`
  return {
    view: () => http.get(path),
    accept: () => http.post(`${path}/accept`),
    decline: () => http.post(`${path}/decline`),
  }
}

/** The invitation link: viewing is public, answering needs a logged-in account (D-3). */
export const invitationsApi = {
  view: (token: string) =>
    http.get<InvitationView>(`/api/public/invitations/${encodeURIComponent(token)}`),
  accept: (token: string) =>
    http.post<AcceptedInvitation>(`/api/invitations/${encodeURIComponent(token)}/accept`),
  decline: (token: string) =>
    http.post<void>(`/api/invitations/${encodeURIComponent(token)}/decline`),
}
