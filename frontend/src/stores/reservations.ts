import { defineStore } from 'pinia'
import { ref } from 'vue'

/** Number of my active reservations for the sidebar badge, refreshed whenever they are loaded. */
export const useReservationsStore = defineStore('reservations', () => {
  const count = ref<number | null>(null)

  /** Goes up when a reservation changes outside "My reservations" (undo in a toast), so that page can reload. */
  const changes = ref(0)

  function setCount(value: number): void {
    count.value = value
  }

  function clear(): void {
    count.value = null
  }

  function changed(): void {
    changes.value++
  }

  return { count, changes, changed, setCount, clear }
})
