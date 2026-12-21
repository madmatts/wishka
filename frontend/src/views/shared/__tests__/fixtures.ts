import type { GiverItem, GiverList, PublicItem, PublicList } from '@/types/giver'

const gift = {
  id: 1,
  name: 'Puzzle',
  url: 'https://www.sklep.example/p/1',
  imageUrl: null,
  description: 'Najchętniej 1000 elementów',
  price: 39.99,
  currency: 'PLN',
  priority: 'MUST_HAVE' as const,
}
const occasion = {
  occasion: 'BIRTHDAY' as const,
  occasionLabel: null,
  occasionDate: null,
}

export function giverItem(overrides: Partial<GiverItem> = {}): GiverItem {
  return { ...gift, reservation: { status: 'AVAILABLE', dueAt: null }, ...overrides }
}

export function giverList(overrides: Partial<GiverList> = {}): GiverList {
  return {
    id: 5,
    name: 'Urodziny Ani',
    ownerName: 'Ania Nowak',
    ...occasion,
    items: [giverItem()],
    ...overrides,
  }
}

export function publicItem(overrides: Partial<PublicItem> = {}): PublicItem {
  return { ...gift, reserved: false, reservedByYou: false, ...overrides }
}

export function publicList(overrides: Partial<PublicList> = {}): PublicList {
  return {
    viewerIsOwner: false,
    name: 'Urodziny Ani',
    ownerName: 'Ania Nowak',
    ...occasion,
    items: [publicItem()],
    ...overrides,
  }
}
