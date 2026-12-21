import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '@/api/problem'
import { reservationsApi } from '@/api/reservations'
import { inDays } from '@/components/reservations/dueDate'
import { useReservationsStore } from '@/stores/reservations'
import type { MyReservations } from '@/types/reservations'
import { plugins } from '@/views/__tests__/testing'
import ReservationsView from '../ReservationsView.vue'
import { group, myReservations, reservation } from './fixtures'

vi.mock('@/api/reservations', () => ({
  reservationsApi: {
    list: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    markBought: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    changeDueDate: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
    cancel: vi.fn<(...args: unknown[]) => Promise<unknown>>(),
  },
}))

async function mountView(data: MyReservations) {
  vi.mocked(reservationsApi.list).mockResolvedValue(data)
  const wrapper = mount(ReservationsView, {
    global: { plugins: plugins(), stubs: { teleport: true } },
  })
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.mocked(reservationsApi.list).mockReset()
  vi.mocked(reservationsApi.markBought).mockReset().mockResolvedValue()
  vi.mocked(reservationsApi.changeDueDate).mockReset().mockResolvedValue()
  vi.mocked(reservationsApi.cancel).mockReset().mockResolvedValue()
})

describe('ReservationsView', () => {
  it('explains the empty state', async () => {
    const wrapper = await mountView(myReservations())
    expect(wrapper.get('[data-testid="reservations-empty"]').text()).toContain(
      'Nie masz jeszcze rezerwacji',
    )
  })

  it('shows what the owner changed and which gift is urgent', async () => {
    const wrapper = await mountView(
      myReservations({
        active: [
          group(
            reservation({ dueDate: inDays(1) }),
            reservation({
              id: 8,
              itemName: 'Puzzle 2000',
              changes: {
                previousName: 'Puzzle',
                priceChanged: true,
                previousPrice: null,
                previousCurrency: 'PLN',
                linkChanged: false,
                descriptionChanged: true,
              },
            }),
          ),
        ],
      }),
    )

    const cards = wrapper.findAll('[data-testid="reservation"]')
    expect(cards[0]!.text()).toContain('Został 1 dzień')
    expect(cards[0]!.find('[data-testid="owner-changes"]').exists()).toBe(false)
    const changes = cards[1]!.get('[data-testid="owner-changes"]').text()
    expect(changes).toContain('Nazwa: Puzzle → Puzzle 2000')
    expect(changes).toMatch(/Cena: brak → 249,00\szł/)
    expect(changes).toContain('Zmienił się opis')
    expect(useReservationsStore().count).toBe(2)
  })

  it('marks as bought, extends and cancels after a confirmation', async () => {
    const wrapper = await mountView(myReservations({ active: [group()] }))

    await wrapper.get('[data-testid="bought"]').trigger('click')
    await flushPromises()
    expect(reservationsApi.markBought).toHaveBeenCalledWith(7)

    await wrapper.get('[data-testid="extend"]').trigger('click')
    const date = inDays(30)
    await wrapper.get('#extend-date').setValue(date)
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await flushPromises()
    expect(reservationsApi.changeDueDate).toHaveBeenCalledWith(7, date)
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false)

    await wrapper.get('[data-testid="cancel"]').trigger('click')
    expect(reservationsApi.cancel).not.toHaveBeenCalled()
    await wrapper.get('[data-testid="confirm-cancel"]').trigger('click')
    await flushPromises()
    expect(reservationsApi.cancel).toHaveBeenCalledWith(7)
    expect(reservationsApi.list).toHaveBeenCalledTimes(4)
  })

  it('reloads when the reservation has ended meanwhile', async () => {
    const wrapper = await mountView(myReservations({ active: [group()] }))
    vi.mocked(reservationsApi.markBought).mockRejectedValue(
      new ApiError({ status: 404, code: 'RESERVATION_NOT_FOUND' }),
    )
    await wrapper.get('[data-testid="bought"]').trigger('click')
    await flushPromises()
    expect(reservationsApi.list).toHaveBeenCalledTimes(2)
  })

  it('reloads after a reservation is undone from the toast', async () => {
    await mountView(myReservations({ active: [group()] }))
    useReservationsStore().changed()
    await flushPromises()
    expect(reservationsApi.list).toHaveBeenCalledTimes(2)
  })

  it('says why a reservation ended', async () => {
    const ended = { cancellable: false, url: null }
    const wrapper = await mountView(
      myReservations({
        ended: [
          group(
            reservation({ ...ended, status: 'CANCELLED', ownerAction: 'BOUGHT' }),
            reservation({ ...ended, id: 8, status: 'EXPIRED' }),
            reservation({ ...ended, id: 9, status: 'FULFILLED', cancellable: true }),
          ),
        ],
      }),
    )
    await wrapper.get('[data-testid="tab-ended"]').trigger('click')

    const cards = wrapper.findAll('[data-testid="reservation"]').map((card) => card.text())
    expect(cards[0]).toContain('Właściciel już to ma')
    expect(cards[1]).toContain('Termin minął 14.03.2099')
    expect(cards[2]).toContain('Kupione')
    expect(cards[2]).toContain('Anuluj rezerwację')
    expect(cards[0]).not.toContain('Anuluj rezerwację')
  })
})
