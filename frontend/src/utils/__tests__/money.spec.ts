import { describe, expect, it } from 'vitest'

import { formatPrice, formatPriceInput, parsePrice } from '../money'
import { isHttpUrl, shopHost } from '../shop'

describe('parsePrice', () => {
  it.each([
    ['1 299,00', 1299],
    ['1 299,00', 1299],
    ['1299.5', 1299.5],
    ['1,299.00', 1299],
    ['1.299,00', 1299],
    ['39,99 zł', 39.99],
    ['49,999', 49999],
    ['0', 0],
  ])('reads %s as %d', (text, expected) => {
    expect(parsePrice(text)).toBe(expected)
  })

  it('treats an empty field as no price', () => {
    expect(parsePrice('  ')).toBeNull()
  })

  it.each(['abc', '-5', '12zł34', '9999999999'])('rejects %s', (text) => {
    expect(parsePrice(text)).toBeNaN()
  })
})

describe('formatPrice', () => {
  it('formats by locale', () => {
    // Polish CLDR groups digits only from 10 000 up.
    expect(formatPrice(1299, 'PLN', 'pl').replace(/\s/g, ' ')).toBe('1299,00 zł')
    expect(formatPrice(12999, 'PLN', 'pl').replace(/\s/g, ' ')).toBe('12 999,00 zł')
    expect(formatPrice(1299, 'PLN', 'en').replace(/\s/g, ' ')).toBe('PLN 1,299.00')
  })

  it('fills the price field in the same format it can read back', () => {
    expect(parsePrice(formatPriceInput(1299.5, 'pl'))).toBe(1299.5)
    expect(parsePrice(formatPriceInput(1299.5, 'en'))).toBe(1299.5)
    expect(formatPriceInput(null, 'pl')).toBe('')
  })
})

describe('shop links', () => {
  it('shows the shop host without www', () => {
    expect(shopHost('https://www.mediaexpert.pl/agd/x')).toBe('mediaexpert.pl')
    expect(shopHost(null)).toBeNull()
    expect(shopHost('not a url')).toBeNull()
  })

  it('accepts only http(s) links', () => {
    expect(isHttpUrl('https://x-kom.pl/p/1')).toBe(true)
    expect(isHttpUrl('javascript:alert(1)')).toBe(false)
    expect(isHttpUrl('ftp://example.com')).toBe(false)
    expect(isHttpUrl('x-kom.pl/p/1')).toBe(false)
  })
})
