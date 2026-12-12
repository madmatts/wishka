import { describe, expect, it } from 'vitest'

import { daysUntil, localDate } from '../occasion'

describe('occasion dates', () => {
  const today = new Date(2026, 11, 12, 23, 30) // late evening still counts as today

  it('counts calendar days from today', () => {
    expect(daysUntil('2026-12-12', today)).toBe(0)
    expect(daysUntil('2026-12-13', today)).toBe(1)
    expect(daysUntil('2026-12-24', today)).toBe(12)
    expect(daysUntil('2027-12-24', today)).toBe(377)
    expect(daysUntil('2026-12-01', today)).toBe(-11)
  })

  it('reads an ISO date as a local date', () => {
    const date = localDate('2027-03-14')
    expect([date.getFullYear(), date.getMonth(), date.getDate()]).toEqual([2027, 2, 14])
  })
})
