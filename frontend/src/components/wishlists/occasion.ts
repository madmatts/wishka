import { Baby, Cake, Flower2, Gem, Gift, Sparkles, TreePine } from '@lucide/vue'
import type { Component } from 'vue'

import type { Occasion } from '@/types/api'

/** Occasions in the order of the form (D-13), each with its icon (design P3 listform). */
export const OCCASIONS: readonly { value: Occasion; icon: Component }[] = [
  { value: 'BIRTHDAY', icon: Cake },
  { value: 'NAME_DAY', icon: Flower2 },
  { value: 'CHRISTMAS', icon: TreePine },
  { value: 'WEDDING', icon: Gem },
  { value: 'BABY', icon: Baby },
  { value: 'OTHER', icon: Sparkles },
]

export function occasionIcon(occasion: Occasion | null): Component {
  return OCCASIONS.find((entry) => entry.value === occasion)?.icon ?? Gift
}

/** Days from today (local calendar) to an ISO date; negative when it has passed. */
export function daysUntil(isoDate: string, today: Date = new Date()): number {
  const [year, month, day] = isoDate.split('-').map(Number)
  const target = Date.UTC(year!, month! - 1, day!)
  const start = Date.UTC(today.getFullYear(), today.getMonth(), today.getDate())
  return Math.round((target - start) / 86_400_000)
}

/** An ISO date (`2027-03-14`) as a local Date at midnight, for formatting without a time-zone shift. */
export function localDate(isoDate: string): Date {
  const [year, month, day] = isoDate.split('-').map(Number)
  return new Date(year!, month! - 1, day!)
}
