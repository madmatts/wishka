import { daysUntil } from '@/components/wishlists/occasion'

const DEFAULT_DAYS = 7

/** A local calendar day as an ISO date (`2027-03-14`). */
export function isoDate(date: Date): string {
  const month = String(date.getMonth() + 1).padStart(2, '0')
  return `${date.getFullYear()}-${month}-${String(date.getDate()).padStart(2, '0')}`
}

export function inDays(days: number, today: Date = new Date()): string {
  return isoDate(new Date(today.getFullYear(), today.getMonth(), today.getDate() + days))
}

/** The latest due date the backend accepts without an occasion: a year ahead. */
export function inOneYear(today: Date = new Date()): string {
  return isoDate(new Date(today.getFullYear() + 1, today.getMonth(), today.getDate() - 1))
}

export interface DueDateChoice {
  /** The occasion, if it's still ahead: the default, and the latest sensible day for a gift. */
  occasion: string | null
  /** In 7 days; null when the occasion comes first. */
  week: string | null
  initial: string
  min: string
  max: string
}

/** What to offer when reserving (D-37): the occasion date if it's in the future, otherwise 7 days. */
export function dueDateChoice(
  occasionDate: string | null,
  today: Date = new Date(),
): DueDateChoice {
  const occasion = occasionDate && daysUntil(occasionDate, today) > 0 ? occasionDate : null
  const week = inDays(DEFAULT_DAYS, today)
  return {
    occasion,
    week: occasion && week >= occasion ? null : week,
    initial: occasion ?? week,
    min: isoDate(today),
    max: occasion ?? inOneYear(today),
  }
}
