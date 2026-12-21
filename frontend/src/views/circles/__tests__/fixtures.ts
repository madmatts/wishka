import type { OwnerCircleDetail, OwnerCircleSummary } from '@/types/api'

export function circleSummary(overrides: Partial<OwnerCircleSummary> = {}): OwnerCircleSummary {
  return {
    id: 1,
    name: 'Rodzina',
    memberCount: 6,
    pendingInvitationCount: 2,
    memberPreview: ['Krystyna Nowak', 'Tadeusz', 'Marta Wiśniewska'],
    createdAt: '2026-12-01T10:00:00Z',
    ...overrides,
  }
}

export function circleDetail(overrides: Partial<OwnerCircleDetail> = {}): OwnerCircleDetail {
  return {
    id: 1,
    name: 'Rodzina',
    members: [
      {
        userId: 11,
        displayName: 'Krystyna Nowak',
        email: 'krystyna@example.com',
        invitedEmail: null,
        joinedAt: '2026-12-02T10:00:00Z',
      },
      {
        userId: 12,
        displayName: 'Tadeusz',
        email: 'tata.firma@example.com',
        invitedEmail: 'tata@example.com',
        joinedAt: '2026-12-03T10:00:00Z',
      },
    ],
    invitations: [
      {
        id: 21,
        email: 'wujek@example.com',
        status: 'PENDING',
        expiresAt: new Date(Date.now() + 5 * 86_400_000 - 60_000).toISOString(),
        sentAt: '2026-12-15T10:00:00Z',
        claimedByName: 'Wujek Staszek',
      },
      {
        id: 22,
        email: 'ola@example.com',
        status: 'EXPIRED',
        expiresAt: '2026-12-01T10:00:00Z',
        sentAt: '2026-11-24T10:00:00Z',
        claimedByName: null,
      },
    ],
    createdAt: '2026-12-01T10:00:00Z',
    updatedAt: '2026-12-01T10:00:00Z',
    ...overrides,
  }
}
