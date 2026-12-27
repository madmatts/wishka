import type { LocationQuery, RouteLocationRaw } from 'vue-router'

/**
 * Android's share sheet opens `/share?url=…&text=…&title=…` (manifest `share_target`). Most shop apps put the link into
 * the text ("Look at this! https://…"), so the first link found anywhere counts.
 */
export function sharedItemLocation(query: LocationQuery): RouteLocationRaw {
  const link = [query.url, query.text, query.title]
    .map((value) => (typeof value === 'string' ? /https?:\/\/\S+/i.exec(value)?.[0] : undefined))
    .find((value) => value !== undefined)
  return { name: 'item-new', query: { source: 'share', ...(link ? { url: link } : {}) } }
}
