import { describe, expect, it, vi } from 'vitest'

vi.mock('@/components/layout/AppShell.vue', () => ({ default: {} }))

import router, { safeRedirect, verificationReturnPath } from '../index'

describe('safeRedirect', () => {
  it('accepts paths inside the app', () => {
    expect(safeRedirect('/profile')).toBe('/profile')
  })

  it('rejects absolute and protocol-relative URLs (open redirect)', () => {
    expect(safeRedirect('https://evil.example')).toBeUndefined()
    expect(safeRedirect('//evil.example')).toBeUndefined()
    expect(safeRedirect(undefined)).toBeUndefined()
  })
})

describe('verificationReturnPath', () => {
  const token = 'a'.repeat(43)

  it('accepts only invitations and public lists', () => {
    expect(verificationReturnPath(`/invite/${token}`)).toBe(`/invite/${token}`)
    expect(verificationReturnPath(`/l/${token}`)).toBe(`/l/${token}`)
    expect(verificationReturnPath('/items')).toBeUndefined()
    expect(verificationReturnPath(`https://evil.example/l/${token}`)).toBeUndefined()
  })
})

describe('shared list routes', () => {
  it('matches a shared list and its items', () => {
    expect(router.resolve('/shared/lists/5').name).toBe('shared-list')
    expect(router.resolve('/shared/lists/5/items/9').name).toBe('shared-item')
  })
})
