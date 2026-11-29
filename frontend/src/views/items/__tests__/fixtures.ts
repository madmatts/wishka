import type { ItemPreview, OwnerItem } from '@/types/api'

export function ownerItem(overrides: Partial<OwnerItem> = {}): OwnerItem {
  return {
    id: 1,
    name: 'Ekspres do kawy De’Longhi Magnifica S',
    url: 'https://www.mediaexpert.pl/agd-male/ekspres',
    imageUrl: '/api/images/0b6c3a1e-1111-4222-8333-444455556666.jpg',
    description: 'Automatyczny ekspres.',
    price: 1299,
    currency: 'PLN',
    priority: 'MUST_HAVE',
    note: 'Sprawdzić promocję',
    status: 'ACTIVE',
    statusChangedAt: '2026-11-02T10:00:00Z',
    createdAt: '2026-11-02T10:00:00Z',
    updatedAt: '2026-11-02T10:00:00Z',
    ...overrides,
  }
}

export function preview(overrides: Partial<ItemPreview> = {}): ItemPreview {
  return {
    outcome: 'FOUND',
    url: 'https://www.mediaexpert.pl/agd-male/ekspres',
    name: 'Ekspres do kawy',
    description: 'Automatyczny ekspres.',
    price: 1299,
    currency: 'PLN',
    imageId: '0b6c3a1e-1111-4222-8333-444455556666',
    imageUrl: '/api/images/0b6c3a1e-1111-4222-8333-444455556666.jpg',
    missing: [],
    ...overrides,
  }
}
