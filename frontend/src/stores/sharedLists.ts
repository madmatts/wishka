import { defineStore } from 'pinia'
import { ref } from 'vue'

/** Number of lists shared with me for the sidebar badge, refreshed whenever "Shared with me" is loaded. */
export const useSharedListsStore = defineStore('sharedLists', () => {
  const count = ref<number | null>(null)

  function setCount(value: number): void {
    count.value = value
  }

  function clear(): void {
    count.value = null
  }

  return { count, setCount, clear }
})
