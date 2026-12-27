import { describe, expect, it } from 'vitest'

import { safePath } from '../messages'
import { sharedItemLocation } from '../share'

describe('safePath', () => {
  it('opens only pages of this app', () => {
    expect(safePath('/reservations')).toBe('/reservations')
    expect(safePath('/')).toBe('/')
    for (const path of ['//evil.example', '/\\evil.example', 'https://evil.example', '', 7, null]) {
      expect(safePath(path)).toBe('/notifications')
    }
  })
})

describe('sharedItemLocation', () => {
  it('finds the link wherever the other app put it', () => {
    const link = 'https://www.x-kom.pl/p/1'
    const expected = { name: 'item-new', query: { source: 'share', url: link } }
    expect(sharedItemLocation({ url: link })).toEqual(expected)
    expect(sharedItemLocation({ title: 'Procesor', text: `Zobacz to! ${link} teraz` })).toEqual(
      expected,
    )
    expect(sharedItemLocation({ title: 'Procesor', text: 'bez linku' })).toEqual({
      name: 'item-new',
      query: { source: 'share' },
    })
  })
})
