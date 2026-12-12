<script setup lang="ts">
import { CircleAlert, ClipboardPaste, Image, Pencil, Smartphone } from '@lucide/vue'
import { storeToRefs } from 'pinia'
import { computed, onBeforeUnmount, onMounted, ref, useTemplateRef } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'

import { itemsApi } from '@/api/items'
import { wishlistsApi } from '@/api/wishlists'
import { ApiError } from '@/api/problem'
import ItemForm from '@/components/items/ItemForm.vue'
import ItemLimitSheet from '@/components/items/ItemLimitSheet.vue'
import OutcomeBanner from '@/components/items/OutcomeBanner.vue'
import { draftFromPreview, emptyDraft, type ItemDraft } from '@/components/items/itemDraft'
import { useApiErrorToast } from '@/composables/useApiErrorToast'
import { DESKTOP_QUERY, useMediaQuery } from '@/composables/useMediaQuery'
import { useAuthStore } from '@/stores/auth'
import { usePageStore } from '@/stores/page'
import { useToastStore } from '@/stores/toast'
import type { ItemPreview, ItemRequest } from '@/types/api'
import { formatPrice, parsePrice } from '@/utils/money'
import { isHttpUrl } from '@/utils/shop'

/**
 * "Paste a link → preview → edit → save" (CLAUDE.md §8, design P2 additem-*). Every path ends on the editable form:
 * blocked shops, timeouts and pages without data keep the link and let the owner type the rest.
 */
type Phase = 'enter' | 'loading' | 'form'

const { t, locale } = useI18n()
const route = useRoute()
const router = useRouter()
const toast = useToastStore()
const page = usePageStore()
const { user } = storeToRefs(useAuthStore())
const { showError } = useApiErrorToast()
const isDesktop = useMediaQuery(DESKTOP_QUERY)

const manual = ref(route.query.manual === '1')
const fromShare = route.query.source === 'share'
/** Opened from a list's "New item": the saved item is added to that list. */
const listId =
  typeof route.query.list === 'string' && /^\d+$/.test(route.query.list)
    ? Number(route.query.list)
    : null
const phase = ref<Phase>(manual.value ? 'form' : 'enter')
const urlText = ref(typeof route.query.url === 'string' ? route.query.url : '')
const urlError = ref<string | null>(null)
const preview = ref<ItemPreview | null>(null)
const draft = ref<ItemDraft>(emptyDraft())
const saving = ref(false)
const limit = ref<number | null>(null)
const form = useTemplateRef<InstanceType<typeof ItemForm>>('form')
let controller: AbortController | null = null

const shopImage = computed(() =>
  preview.value?.imageId && preview.value.imageUrl
    ? { id: preview.value.imageId, url: preview.value.imageUrl }
    : null,
)
const previewPrice = computed(() => {
  const amount = parsePrice(draft.value.priceText)
  return amount === null || Number.isNaN(amount)
    ? null
    : formatPrice(amount, draft.value.currency, locale.value)
})

onMounted(() => {
  if (manual.value) {
    page.setTitle(t('items.add.titleManual'))
  } else if (urlText.value) {
    void fetchPreview()
  }
})
onBeforeUnmount(() => {
  controller?.abort()
  page.setTitle(null)
})

async function pasteFromClipboard(): Promise<void> {
  try {
    const text = (await navigator.clipboard.readText()).trim()
    if (isHttpUrl(text)) {
      urlText.value = text
      await fetchPreview()
      return
    }
  } catch {
    // Not allowed or not supported: the field is right below.
  }
  toast.show('info', 'items.add.clipboardEmpty')
  document.getElementById('add-url')?.focus()
}

async function fetchPreview(): Promise<void> {
  const url = urlText.value.trim()
  urlError.value = null
  if (!isHttpUrl(url)) {
    urlError.value = 'errors.URL_NOT_ALLOWED'
    return
  }
  phase.value = 'loading'
  controller = new AbortController()
  try {
    const result = await itemsApi.preview(url, controller.signal)
    preview.value = result
    draft.value = draftFromPreview(result, locale.value)
    phase.value = 'form'
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') {
      return
    }
    if (error instanceof ApiError && error.code === 'URL_NOT_ALLOWED') {
      urlError.value = 'errors.URL_NOT_ALLOWED'
      phase.value = 'enter'
      return
    }
    // Rate limit, network trouble: keep the link and let the owner fill in the rest.
    showError(error)
    startManualWithLink(url)
  } finally {
    controller = null
  }
}

function abortAndFillIn(): void {
  controller?.abort()
  startManualWithLink(urlText.value.trim())
}

function startManualWithLink(url: string): void {
  preview.value = null
  draft.value = emptyDraft(url)
  phase.value = 'form'
}

function addWithoutLink(): void {
  manual.value = true
  page.setTitle(t('items.add.titleManual'))
  preview.value = null
  draft.value = emptyDraft()
  phase.value = 'form'
}

async function save(request: ItemRequest): Promise<void> {
  saving.value = true
  try {
    const created = await itemsApi.create(request)
    toast.show('success', 'items.toast.added', { name: created.name })
    if (listId !== null) {
      // "New item" from a list (design P3 list): the item also goes on that list.
      try {
        await wishlistsApi.addItem(listId, created.id)
      } catch (error) {
        showError(error)
      }
      await router.push({ name: 'list', params: { id: listId } })
      return
    }
    await router.push({ name: 'items' })
  } catch (error) {
    if (error instanceof ApiError && error.code === 'ITEM_LIMIT_REACHED') {
      limit.value = Number(error.params.max ?? 5)
      return
    }
    const code = form.value?.applyApiError(error)
    if (code !== 'VALIDATION_FAILED') {
      showError(error)
    }
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div
    class="grid items-start gap-10"
    :class="{ 'lg:grid-cols-[minmax(0,40rem)_20rem]': phase === 'form' }"
  >
    <div class="flex flex-col gap-5" :class="{ 'section-card max-w-160': isDesktop }">
      <div v-if="fromShare" class="banner banner-info" role="status">
        <Smartphone class="icon" aria-hidden="true" />
        <div>
          <strong>{{ t('items.add.shared') }}</strong>
          <p>{{ t('items.add.sharedText') }}</p>
        </div>
      </div>

      <!-- Step 1: the link -->
      <template v-if="phase !== 'form'">
        <template v-if="phase === 'enter'">
          <button
            type="button"
            class="btn btn-secondary btn-lg btn-block lg:hidden"
            @click="pasteFromClipboard"
          >
            <ClipboardPaste class="icon" aria-hidden="true" />{{ t('items.add.paste') }}
          </button>
          <div class="t-caption flex items-center gap-3 lg:hidden" role="separator">
            <span class="bg-border h-px flex-1"></span>{{ t('items.add.orType')
            }}<span class="bg-border h-px flex-1"></span>
          </div>
        </template>
        <form class="flex flex-col gap-5" novalidate @submit.prevent="fetchPreview">
          <div class="field">
            <label class="label" for="add-url">{{ t('items.add.urlLabel') }}</label>
            <input
              id="add-url"
              v-model="urlText"
              class="input"
              :class="{ 'is-error': urlError }"
              type="url"
              inputmode="url"
              autocomplete="off"
              placeholder="https://…"
              :readonly="phase === 'loading'"
              :aria-invalid="urlError ? 'true' : undefined"
              :aria-describedby="urlError ? 'add-url-error' : 'add-url-hint'"
            />
            <span v-if="urlError" id="add-url-error" class="error-text">
              <CircleAlert class="icon icon-sm" aria-hidden="true" />{{ t(urlError) }}
            </span>
            <span v-else id="add-url-hint" class="hint">{{ t('items.add.urlHint') }}</span>
          </div>

          <div v-if="urlError" class="card flex flex-col gap-2 p-4">
            <span class="t-label">{{ t('items.add.whatWorks') }}</span>
            <ul class="t-caption m-0 flex list-disc flex-col gap-1 pl-4.5">
              <li>{{ t('items.add.whatWorks1') }}</li>
              <li>{{ t('items.add.whatWorks2') }}</li>
            </ul>
          </div>

          <div
            v-if="phase === 'loading'"
            class="card flex flex-col gap-4 p-4"
            aria-busy="true"
            data-testid="preview-loading"
          >
            <div class="flex items-center gap-3">
              <span class="spinner text-primary" aria-hidden="true"></span>
              <div class="flex flex-col">
                <span class="t-label" role="status">{{ t('items.add.loadingTitle') }}</span>
                <span class="t-caption">{{ t('items.add.loadingText') }}</span>
              </div>
            </div>
            <div class="skeleton h-40 rounded-md"></div>
            <div class="skeleton h-4.5 w-[85%]"></div>
            <div class="skeleton h-4.5 w-[40%]"></div>
          </div>

          <button
            v-if="phase === 'loading'"
            type="button"
            class="btn btn-ghost self-start"
            @click="abortAndFillIn"
          >
            {{ t('items.add.abort') }}
          </button>
          <button v-else type="button" class="btn btn-ghost self-start" @click="addWithoutLink">
            <Pencil class="icon" aria-hidden="true" />{{ t('items.add.withoutLink') }}
          </button>

          <div class="action-bar">
            <button
              type="submit"
              class="btn btn-primary btn-lg btn-block lg:w-auto"
              :disabled="phase === 'loading' || urlText.trim() === ''"
            >
              {{ t('items.add.fetch') }}
            </button>
          </div>
        </form>
      </template>

      <!-- Step 2: check and complete -->
      <ItemForm
        v-else
        ref="form"
        v-model="draft"
        id-prefix="add"
        :missing="preview?.missing ?? []"
        :shop-image="shopImage"
        :link-position="manual ? 'bottom' : 'top'"
        :link-optional="manual"
        @submit="save"
      >
        <template #afterLink>
          <OutcomeBanner v-if="preview" :outcome="preview.outcome" />
        </template>
        <template #actions>
          <div class="action-bar">
            <button
              type="button"
              class="btn btn-ghost btn-lg hidden lg:inline-flex"
              @click="router.push({ name: 'items' })"
            >
              {{ t('common.cancel') }}
            </button>
            <button
              type="submit"
              class="btn btn-primary btn-lg btn-block lg:w-auto"
              :disabled="saving"
            >
              {{ t('items.add.save') }}
            </button>
          </div>
        </template>
      </ItemForm>
    </div>

    <!-- Desktop: how givers will see it (design P2 additem-form-desktop). -->
    <aside v-if="phase === 'form' && isDesktop" class="card flex flex-col gap-3 p-5">
      <span class="t-overline">{{ t('items.add.previewTitle') }}</span>
      <div
        class="thumb thumb-lg overflow-hidden"
        :class="{ 'bg-white': draft.image }"
        aria-hidden="true"
      >
        <img
          v-if="draft.image"
          :src="draft.image.url"
          alt=""
          class="h-full w-full object-contain"
        />
        <Image v-else class="icon icon-xl" />
      </div>
      <span class="t-h3 text-base break-words">{{
        draft.name || t('items.form.namePlaceholder')
      }}</span>
      <span v-if="previewPrice" class="t-price">{{ previewPrice }}</span>
      <p class="t-caption">{{ t('items.add.previewNote') }}</p>
    </aside>
  </div>

  <ItemLimitSheet
    v-if="limit !== null && user"
    :max="limit"
    :email="user.email"
    @close="limit = null"
  />
</template>
