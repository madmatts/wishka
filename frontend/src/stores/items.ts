import { defineStore } from 'pinia'
import { ref } from 'vue'

import { itemsApi } from '@/api/items'
import type { ItemList } from '@/types/api'

/** Item counts for the sidebar badge and the Active/Archive tabs, refreshed whenever a list is loaded. */
export const useItemsStore = defineStore('items', () => {
  const activeCount = ref<number | null>(null)
  const archiveCount = ref<number | null>(null)

  function setCounts(list: Pick<ItemList, 'activeCount' | 'archiveCount'>): void {
    activeCount.value = list.activeCount
    archiveCount.value = list.archiveCount
  }

  async function refreshCounts(): Promise<void> {
    setCounts(await itemsApi.list('ACTIVE'))
  }

  function clear(): void {
    activeCount.value = null
    archiveCount.value = null
  }

  return { activeCount, archiveCount, setCounts, refreshCounts, clear }
})
