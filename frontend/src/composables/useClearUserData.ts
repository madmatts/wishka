import { useCirclesStore } from '@/stores/circles'
import { useItemsStore } from '@/stores/items'
import { useListsStore } from '@/stores/lists'
import { useNotificationsStore } from '@/stores/notifications'
import { useReservationsStore } from '@/stores/reservations'
import { useSharedListsStore } from '@/stores/sharedLists'

/** Empties what the app remembers about the user, for logout and account deletion: the device may be shared. */
export function useClearUserData(): () => void {
  const stores = [
    useItemsStore(),
    useListsStore(),
    useCirclesStore(),
    useSharedListsStore(),
    useReservationsStore(),
    useNotificationsStore(),
  ]
  return () => stores.forEach((store) => store.clear())
}
