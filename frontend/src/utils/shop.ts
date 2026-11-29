/** "https://www.mediaexpert.pl/agd/…" → "mediaexpert.pl"; `null` for no or invalid link. */
export function shopHost(url: string | null): string | null {
  if (!url) {
    return null
  }
  try {
    return new URL(url).hostname.replace(/^www\./, '')
  } catch {
    return null
  }
}

/** Only http(s) links are ever opened or saved (givers click them later). */
export function isHttpUrl(text: string): boolean {
  try {
    const url = new URL(text.trim())
    return (url.protocol === 'http:' || url.protocol === 'https:') && url.hostname.length > 0
  } catch {
    return false
  }
}
