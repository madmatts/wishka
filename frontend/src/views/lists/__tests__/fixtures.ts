import type { WishlistDetail, WishlistSummary } from '@/types/api'

export function summary(overrides: Partial<WishlistSummary> = {}): WishlistSummary {
  return {
    id: 7,
    name: 'Gwiazdka 2027',
    occasion: 'CHRISTMAS',
    occasionLabel: null,
    occasionDate: null,
    itemCount: 8,
    shareLink: null,
    sharedWith: [],
    createdAt: '2026-12-01T10:00:00Z',
    updatedAt: '2026-12-01T10:00:00Z',
    ...overrides,
  }
}

export function detail(overrides: Partial<WishlistDetail> = {}): WishlistDetail {
  return {
    id: 7,
    name: 'Gwiazdka 2027',
    occasion: 'CHRISTMAS',
    occasionLabel: null,
    occasionDate: null,
    items: [],
    shareLink: null,
    sharedWith: [],
    createdAt: '2026-12-01T10:00:00Z',
    updatedAt: '2026-12-01T10:00:00Z',
    ...overrides,
  }
}
