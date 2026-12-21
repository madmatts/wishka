import { describe, expect, it } from 'vitest'

import { dueDateChoice } from '../dueDate'

const today = new Date(2026, 11, 21)

describe('dueDateChoice', () => {
  it('prefers the occasion and allows nothing later', () => {
    expect(dueDateChoice('2027-03-14', today)).toEqual({
      occasion: '2027-03-14',
      week: '2026-12-28',
      initial: '2027-03-14',
      min: '2026-12-21',
      max: '2027-03-14',
    })
  })

  it('leaves out "in 7 days" when the occasion comes first', () => {
    expect(dueDateChoice('2026-12-24', today).week).toBeNull()
  })

  it('falls back to 7 days without an occasion ahead', () => {
    for (const occasion of [null, '2026-12-21', '2026-01-01']) {
      const choice = dueDateChoice(occasion, today)
      expect(choice.occasion).toBeNull()
      expect(choice.initial).toBe('2026-12-28')
      expect(choice.max).toBe('2027-12-20')
    }
  })
})
