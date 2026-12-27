import { createI18n } from 'vue-i18n'

import { appConfig } from '@/config'
import en from '@/locales/en.json'
import pl from '@/locales/pl.json'
import { DEFAULT_LOCALE, rememberLocale, type AppLocale } from './locale'

/**
 * The brand name is injected from configuration as `app.name`, so translations reference it with the
 * linked message `@:app.name` instead of a literal (CLAUDE.md golden rule 4 + branding).
 */
const brand = { app: { name: appConfig.appName } }

export type MessageSchema = typeof pl & typeof brand

const numberFormats = {
  pl: {
    money: { style: 'currency', currency: 'PLN', currencyDisplay: 'symbol' },
    decimal: { style: 'decimal', minimumFractionDigits: 0, maximumFractionDigits: 2 },
  },
  en: {
    money: { style: 'currency', currency: 'PLN', currencyDisplay: 'code' },
    decimal: { style: 'decimal', minimumFractionDigits: 0, maximumFractionDigits: 2 },
  },
} as const

const datetimeFormats = {
  pl: {
    short: { year: 'numeric', month: '2-digit', day: '2-digit' },
    dayMonth: { month: '2-digit', day: '2-digit' },
    long: { year: 'numeric', month: 'long', day: 'numeric' },
    time: { hour: '2-digit', minute: '2-digit' },
  },
  en: {
    short: { year: 'numeric', month: 'short', day: 'numeric' },
    dayMonth: { month: 'short', day: 'numeric' },
    long: { year: 'numeric', month: 'long', day: 'numeric' },
    time: { hour: '2-digit', minute: '2-digit' },
  },
} as const

/**
 * Polish plurals have three forms: 1 pole, 2–4 pola (except 12–14), 5+ pól. Messages use
 * `one | few | many`, e.g. "Popraw {count} pole | Popraw {count} pola | Popraw {count} pól".
 */
export function polishPlural(choice: number): number {
  const n = Math.abs(choice)
  if (n === 1) {
    return 0
  }
  const lastDigit = n % 10
  const lastTwo = n % 100
  return lastDigit >= 2 && lastDigit <= 4 && (lastTwo < 12 || lastTwo > 14) ? 1 : 2
}

export function createAppI18n(locale: AppLocale = DEFAULT_LOCALE) {
  return createI18n<[MessageSchema], AppLocale, false>({
    legacy: false,
    locale,
    fallbackLocale: DEFAULT_LOCALE,
    messages: { pl: { ...pl, ...brand }, en: { ...en, ...brand } },
    numberFormats,
    datetimeFormats,
    pluralRules: { pl: polishPlural },
    missingWarn: import.meta.env.DEV,
    fallbackWarn: import.meta.env.DEV,
  })
}

export type AppI18n = ReturnType<typeof createAppI18n>

/** Switches the UI language, updates `<html lang>` and remembers the choice on this device. */
export function applyLocale(i18n: AppI18n, locale: AppLocale): void {
  i18n.global.locale.value = locale
  document.documentElement.lang = locale
  rememberLocale(locale)
}
