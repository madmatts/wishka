/** Same rule as registration: something@something.tld, no spaces. The backend validates again. */
const EMAIL_PATTERN = /^[^\s@,;]+@[^\s@,;]+\.[^\s@,;]+$/

export const MAX_INVITE_EMAILS = 10

export function isEmail(value: string): boolean {
  return EMAIL_PATTERN.test(value)
}

/** Splits typed or pasted text on commas, semicolons, spaces and new lines (design P4: "comma or Enter"). */
export function splitEmails(text: string): string[] {
  return text
    .split(/[\s,;]+/)
    .map((part) => part.trim())
    .filter(Boolean)
}
