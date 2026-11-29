import { defineStore } from 'pinia'
import { ref } from 'vue'

/**
 * A page title that depends on data (e.g. the item's name), shown by the shell instead of the route's `titleKey`.
 * Views set it when their data arrives and clear it when they unmount.
 */
export const usePageStore = defineStore('page', () => {
  const title = ref<string | null>(null)

  function setTitle(value: string | null): void {
    title.value = value
  }

  return { title, setTitle }
})
