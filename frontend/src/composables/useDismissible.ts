import { ref, type Ref } from 'vue'

/** A hint the user can put away for good on this device. */
export function useDismissible(name: string): { dismissed: Ref<boolean>; dismiss: () => void } {
  const key = `wishka.dismissed.${name}`
  const dismissed = ref(localStorage.getItem(key) === '1')
  return {
    dismissed,
    dismiss: () => {
      localStorage.setItem(key, '1')
      dismissed.value = true
    },
  }
}
