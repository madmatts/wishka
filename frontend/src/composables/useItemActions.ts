import { ref } from 'vue'

import { itemsApi } from '@/api/items'
import { useApiErrorToast } from '@/composables/useApiErrorToast'
import { useToastStore } from '@/stores/toast'
import type { ItemStatus, OwnerItem } from '@/types/api'

function toastKey(status: ItemStatus): string {
  if (status === 'ACTIVE') {
    return 'items.toast.restored'
  }
  return status === 'DELETED' ? 'items.toast.deleted' : 'items.toast.archived'
}

/**
 * Status changes and deletion with an "Undo" toast (design P2 archive-restored). Deleting asks first.
 *
 * @param onChanged called with the updated item after every change (and after an undo), e.g. to reload a list
 */
export function useItemActions(onChanged: (item: OwnerItem) => void | Promise<void>) {
  const toast = useToastStore()
  const { showError } = useApiErrorToast()
  const busyId = ref<number | null>(null)
  const pendingDelete = ref<OwnerItem | null>(null)

  async function setStatus(item: OwnerItem, status: ItemStatus): Promise<void> {
    if (item.status === status) {
      return
    }
    const previous = item.status
    busyId.value = item.id
    try {
      const updated =
        status === 'DELETED'
          ? await itemsApi.remove(item.id)
          : await itemsApi.setStatus(item.id, status)
      await onChanged(updated)
      toast.show(
        'success',
        toastKey(status),
        { name: item.name },
        { labelKey: 'common.undo', run: () => void undo(updated, previous) },
      )
    } catch (error) {
      showError(error)
    } finally {
      busyId.value = null
    }
  }

  async function undo(item: OwnerItem, previous: ItemStatus): Promise<void> {
    try {
      await onChanged(await itemsApi.setStatus(item.id, previous))
      toast.show('info', 'items.toast.undone')
    } catch (error) {
      showError(error)
    }
  }

  function askDelete(item: OwnerItem): void {
    pendingDelete.value = item
  }

  async function confirmDelete(): Promise<void> {
    const item = pendingDelete.value
    pendingDelete.value = null
    if (item) {
      await setStatus(item, 'DELETED')
    }
  }

  return { busyId, pendingDelete, setStatus, askDelete, confirmDelete }
}
