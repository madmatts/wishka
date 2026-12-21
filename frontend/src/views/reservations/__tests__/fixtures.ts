import type { MyReservation, MyReservations, ReservationGroup } from '@/types/reservations'

export function reservation(overrides: Partial<MyReservation> = {}): MyReservation {
  return {
    id: 7,
    itemName: 'Puzzle',
    url: 'https://www.sklep.example/p/1',
    imageUrl: null,
    price: 249,
    currency: 'PLN',
    status: 'CONFIRMED',
    dueDate: '2099-03-14',
    cancellable: true,
    ownerAction: null,
    changes: null,
    ...overrides,
  }
}

export function group(...reservations: MyReservation[]): ReservationGroup {
  return {
    ownerName: 'Ania Nowak',
    listName: 'Urodziny Ani',
    occasion: 'BIRTHDAY',
    occasionLabel: null,
    occasionDate: '2099-03-14',
    reservations: reservations.length ? reservations : [reservation()],
  }
}

export function myReservations(
  groups: { active?: ReservationGroup[]; ended?: ReservationGroup[] } = {},
): MyReservations {
  const size = (list: ReservationGroup[]) =>
    list.reduce((sum, entry) => sum + entry.reservations.length, 0)
  const { active = [], ended = [] } = groups
  return { activeCount: size(active), active, endedCount: size(ended), ended }
}
