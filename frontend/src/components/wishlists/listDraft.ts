import type { Occasion, WishlistDetail, WishlistRequest } from '@/types/api'

/** The list form's state; empty strings stand for "not set". */
export interface ListDraft {
  name: string
  occasion: Occasion | null
  occasionLabel: string
  /** `yyyy-mm-dd` from the date input, or '' */
  occasionDate: string
}

export function emptyListDraft(): ListDraft {
  return { name: '', occasion: null, occasionLabel: '', occasionDate: '' }
}

export function draftFromList(list: WishlistDetail): ListDraft {
  return {
    name: list.name,
    occasion: list.occasion,
    occasionLabel: list.occasionLabel ?? '',
    occasionDate: list.occasionDate ?? '',
  }
}

export function requestFromDraft(draft: ListDraft): WishlistRequest {
  return {
    name: draft.name.trim(),
    occasion: draft.occasion,
    occasionLabel: draft.occasionLabel.trim() || null,
    occasionDate: draft.occasionDate || null,
  }
}
