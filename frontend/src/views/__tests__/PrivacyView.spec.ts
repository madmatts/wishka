import { flushPromises, mount } from '@vue/test-utils'
import { describe, expect, it, vi } from 'vitest'

import PrivacyView from '../PrivacyView.vue'
import { plugins } from './testing'

vi.mock('@/api/earlyAccess', () => ({
  earlyAccessApi: {
    config: vi.fn<(...args: unknown[]) => Promise<unknown>>().mockResolvedValue({
      enabled: true,
      turnstileSiteKey: null,
      contactEmail: 'kontakt@example.test',
    }),
  },
}))

describe('PrivacyView', () => {
  it.each(['pl', 'en'] as const)(
    'renders every section in %s with the configured contact address',
    async (locale) => {
      const wrapper = mount(PrivacyView, { global: { plugins: plugins(locale) } })
      await flushPromises()

      expect(wrapper.findAll('section h2')).toHaveLength(10)
      expect(wrapper.findAll('li').length).toBeGreaterThan(10)
      expect(wrapper.find('a[href="mailto:kontakt@example.test"]').exists()).toBe(true)
      expect(wrapper.text()).toContain('Mateusz Grzędowski')
      expect(wrapper.text()).not.toMatch(/\{\w+\}|privacy\.sections/)
    },
  )
})
