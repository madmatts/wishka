import { onBeforeUnmount, ref, type Ref } from 'vue'

/** Desktop layout breakpoint, same as Tailwind's `lg` (64rem). */
export const DESKTOP_QUERY = '(min-width: 64rem)'

/** Reactive `window.matchMedia(query).matches`. */
export function useMediaQuery(query: string): Ref<boolean> {
  const media = typeof window !== 'undefined' && window.matchMedia ? window.matchMedia(query) : null
  const matches = ref(media?.matches ?? false)
  const update = (event: MediaQueryListEvent) => (matches.value = event.matches)
  media?.addEventListener('change', update)
  onBeforeUnmount(() => media?.removeEventListener('change', update))
  return matches
}
