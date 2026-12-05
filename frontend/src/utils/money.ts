/** Money and price input helpers. The app never handles money (golden rule 5): these only display and parse prices. */

export const CURRENCIES = ['PLN', 'EUR', 'USD', 'GBP'] as const

/** "1 299,00 zł" (pl) / "PLN 1,299.00" (en). */
export function formatPrice(amount: number, currency: string, locale: string): string {
  try {
    return new Intl.NumberFormat(locale, {
      style: 'currency',
      currency,
      currencyDisplay: locale === 'pl' ? 'symbol' : 'code',
    }).format(amount)
  } catch {
    return `${amount.toFixed(2)} ${currency}`
  }
}

/** The amount as it appears in the price field: "1 299,00" (pl) / "1,299.00" (en). */
export function formatPriceInput(amount: number | null, locale: string): string {
  if (amount === null) {
    return ''
  }
  return new Intl.NumberFormat(locale, {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(amount)
}

/**
 * Reads what people type into the price field: "1 299,00", "1299.5", "1,299.00", "39,99 zł".
 * Returns `null` for an empty field and `NaN` for something that is not a price.
 */
export function parsePrice(text: string): number | null {
  // A currency may come before or after the amount ("39,99 zł", "PLN 39.99"), never inside it.
  const raw = text
    .replace(/[\s\u00a0\u202f]/g, '')
    .replace(/^(zł|pln|eur|usd|gbp|€|\$|£)|(zł|pln|eur|usd|gbp|€|\$|£)$/gi, '')
  if (raw === '') {
    return null
  }
  if (!/^\d[\d.,]*$/.test(raw)) {
    return Number.NaN
  }
  const lastComma = raw.lastIndexOf(',')
  const lastDot = raw.lastIndexOf('.')
  let normalized: string
  if (lastComma >= 0 && lastDot >= 0) {
    const decimal = lastComma > lastDot ? ',' : '.'
    const grouping = decimal === ',' ? '.' : ','
    normalized = raw.split(grouping).join('').replace(decimal, '.')
  } else if (lastComma >= 0 || lastDot >= 0) {
    const separator = lastComma >= 0 ? ',' : '.'
    const parts = raw.split(separator)
    const thousands = parts.length > 2 || parts[parts.length - 1]?.length === 3
    normalized = thousands ? parts.join('') : raw.replace(separator, '.')
  } else {
    normalized = raw
  }
  const value = Number(normalized)
  if (!Number.isFinite(value) || value < 0 || value > 999_999_999.99) {
    return Number.NaN
  }
  return Math.round(value * 100) / 100
}
