import { defineStore } from 'pinia'
import { ref } from 'vue'

/** Number of the owner's circles for the sidebar badge, refreshed whenever the overview is loaded or changes. */
export const useCirclesStore = defineStore('circles', () => {
  const count = ref<number | null>(null)

  function setCount(value: number): void {
    count.value = value
  }

  function clear(): void {
    count.value = null
  }

  return { count, setCount, clear }
})
