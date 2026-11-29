import type { ItemPreview, ItemPriority, ItemRequest, OwnerItem } from '@/types/api'
import { formatPriceInput, parsePrice } from '@/utils/money'

export interface DraftImage {
  id: string
  url: string
}

/** What the item form edits: text as typed (price included), plus the chosen photo. */
export interface ItemDraft {
  name: string
  url: string
  priceText: string
  currency: string
  priority: ItemPriority
  description: string
  note: string
  image: DraftImage | null
}

export function emptyDraft(url = ''): ItemDraft {
  return {
    name: '',
    url,
    priceText: '',
    currency: 'PLN',
    priority: 'NICE_TO_HAVE',
    description: '',
    note: '',
    image: null,
  }
}

export function draftFromPreview(preview: ItemPreview, locale: string): ItemDraft {
  return {
    ...emptyDraft(preview.url),
    name: preview.name ?? '',
    priceText: formatPriceInput(preview.price, locale),
    currency: preview.currency ?? 'PLN',
    priority: 'MUST_HAVE',
    description: preview.description ?? '',
    image:
      preview.imageId && preview.imageUrl ? { id: preview.imageId, url: preview.imageUrl } : null,
  }
}

export function draftFromItem(item: OwnerItem, locale: string): ItemDraft {
  return {
    name: item.name,
    url: item.url ?? '',
    priceText: formatPriceInput(item.price, locale),
    currency: item.currency,
    priority: item.priority,
    description: item.description ?? '',
    note: item.note ?? '',
    image: item.imageUrl ? { id: imageIdFromUrl(item.imageUrl), url: item.imageUrl } : null,
  }
}

/** "/api/images/<uuid>.jpg" → "<uuid>" */
function imageIdFromUrl(url: string): string {
  return url.substring(url.lastIndexOf('/') + 1).replace(/\.jpg$/, '')
}

function blankToNull(value: string): string | null {
  const trimmed = value.trim()
  return trimmed === '' ? null : trimmed
}

/** Call only after the form validated the draft (price parses, link is http/https). */
export function toRequest(draft: ItemDraft): ItemRequest {
  const price = parsePrice(draft.priceText)
  return {
    name: draft.name.trim(),
    url: blankToNull(draft.url),
    imageId: draft.image?.id ?? null,
    description: blankToNull(draft.description),
    price: price === null || Number.isNaN(price) ? null : price,
    currency: draft.currency,
    priority: draft.priority,
    note: blankToNull(draft.note),
  }
}
