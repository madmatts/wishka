<script setup lang="ts">
import {
  ChevronDown,
  ListMinus,
  EllipsisVertical,
  Gift,
  Pencil,
  RotateCcw,
  ShoppingBag,
  Trash2,
  X,
} from '@lucide/vue'
import { computed, nextTick, onBeforeUnmount, ref, useTemplateRef, watch } from 'vue'
import { useI18n } from 'vue-i18n'

import { DESKTOP_QUERY, useMediaQuery } from '@/composables/useMediaQuery'
import type { ItemStatus, OwnerItem } from '@/types/api'

/**
 * "Options" for an item: edit, mark as bought/received, delete, or restore from the archive. A dropdown on desktop,
 * a bottom sheet on mobile (design P2 item-status).
 */
const props = withDefaults(
  defineProps<{
    item: OwnerItem
    withEdit?: boolean
    /** On a list view: offers "Remove from list" (the item stays in the pool). */
    withRemoveFromList?: boolean
    variant?: 'icon' | 'button'
  }>(),
  { withEdit: false, withRemoveFromList: false, variant: 'icon' },
)
const emit = defineEmits<{
  edit: []
  status: [status: ItemStatus]
  delete: []
  removeFromList: []
}>()

const { t } = useI18n()
const isDesktop = useMediaQuery(DESKTOP_QUERY)
const open = ref(false)
const root = useTemplateRef<HTMLElement>('root')
const menu = useTemplateRef<HTMLElement>('menu')

interface Action {
  key: string
  labelKey: string
  icon: typeof Pencil
  danger?: boolean
  run: () => void
}

const actions = computed<Action[]>(() => {
  const list: Action[] = []
  if (props.withEdit) {
    list.push({
      key: 'edit',
      labelKey: 'items.actions.edit',
      icon: Pencil,
      run: () => emit('edit'),
    })
  }
  if (props.withRemoveFromList) {
    list.push({
      key: 'remove-from-list',
      labelKey: 'lists.remove.action',
      icon: ListMinus,
      run: () => emit('removeFromList'),
    })
  }
  if (props.item.status === 'ACTIVE') {
    list.push(
      {
        key: 'bought',
        labelKey: 'items.actions.bought',
        icon: ShoppingBag,
        run: () => emit('status', 'BOUGHT_BY_OWNER'),
      },
      {
        key: 'received',
        labelKey: 'items.actions.received',
        icon: Gift,
        run: () => emit('status', 'RECEIVED_AS_GIFT'),
      },
    )
  } else {
    list.push({
      key: 'restore',
      labelKey: 'items.actions.restore',
      icon: RotateCcw,
      run: () => emit('status', 'ACTIVE'),
    })
  }
  if (props.item.status !== 'DELETED') {
    list.push({
      key: 'delete',
      labelKey: 'items.actions.delete',
      icon: Trash2,
      danger: true,
      run: () => emit('delete'),
    })
  }
  return list
})

function choose(action: Action): void {
  open.value = false
  action.run()
}

function onDocumentClick(event: MouseEvent): void {
  if (open.value && isDesktop.value && !root.value?.contains(event.target as Node)) {
    open.value = false
  }
}

function onKeydown(event: KeyboardEvent): void {
  if (event.key === 'Escape') {
    open.value = false
  }
}

watch(open, async (isOpen) => {
  if (isOpen) {
    document.addEventListener('click', onDocumentClick, true)
    await nextTick()
    menu.value?.querySelector<HTMLElement>('button')?.focus()
  } else {
    document.removeEventListener('click', onDocumentClick, true)
  }
})
onBeforeUnmount(() => document.removeEventListener('click', onDocumentClick, true))
</script>

<template>
  <div ref="root" class="relative" @keydown="onKeydown">
    <button
      v-if="variant === 'icon'"
      type="button"
      class="btn btn-ghost btn-icon"
      :aria-label="t('items.actions.optionsFor', { name: item.name })"
      aria-haspopup="menu"
      :aria-expanded="open"
      data-testid="item-menu"
      @click.stop.prevent="open = !open"
    >
      <EllipsisVertical class="icon" aria-hidden="true" />
    </button>
    <button
      v-else
      type="button"
      class="btn btn-secondary"
      aria-haspopup="menu"
      :aria-expanded="open"
      data-testid="item-menu"
      @click.stop.prevent="open = !open"
    >
      {{ t('items.actions.changeStatus') }}<ChevronDown class="icon" aria-hidden="true" />
    </button>

    <div
      v-if="open && isDesktop"
      ref="menu"
      class="menu absolute top-full right-0 z-30 mt-1"
      role="menu"
    >
      <template v-for="action in actions" :key="action.key">
        <div v-if="action.danger && actions.length > 1" class="menu-sep" role="separator"></div>
        <button
          type="button"
          class="menu-item"
          :class="{ 'is-danger': action.danger }"
          role="menuitem"
          @click.stop="choose(action)"
        >
          <component :is="action.icon" class="icon" aria-hidden="true" />{{ t(action.labelKey) }}
        </button>
      </template>
    </div>

    <Teleport v-if="open && !isDesktop" to="body">
      <div class="scrim" aria-hidden="true" @click="open = false"></div>
      <div
        ref="menu"
        class="sheet"
        role="dialog"
        aria-modal="true"
        aria-labelledby="item-menu-title"
        @keydown="onKeydown"
      >
        <span class="sheet-handle" aria-hidden="true"></span>
        <div class="flex items-start justify-between gap-2">
          <h2 id="item-menu-title" class="t-h2">
            {{ item.status === 'ACTIVE' ? t('items.status.sheetTitle') : item.name }}
          </h2>
          <button
            type="button"
            class="btn btn-ghost btn-icon -mt-1.5 -mr-3"
            :aria-label="t('common.close')"
            @click="open = false"
          >
            <X class="icon" aria-hidden="true" />
          </button>
        </div>
        <p v-if="item.status === 'ACTIVE'" class="t-caption">{{ t('items.status.sheetText') }}</p>
        <div class="rows">
          <button
            v-for="action in actions"
            :key="action.key"
            type="button"
            class="row-item w-full border-0 bg-transparent text-left"
            :class="{ 'text-danger-700': action.danger }"
            @click="choose(action)"
          >
            <span class="lead" :class="{ 'bg-danger-50 text-danger-700': action.danger }">
              <component :is="action.icon" class="icon" aria-hidden="true" />
            </span>
            <span class="t-body flex-1 font-semibold">{{ t(action.labelKey) }}</span>
          </button>
        </div>
      </div>
    </Teleport>
  </div>
</template>
