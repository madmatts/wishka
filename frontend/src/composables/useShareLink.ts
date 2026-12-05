import { useToastStore } from '@/stores/toast'

/**
 * Shares a link with the system share sheet (mobile) or, where there is none, copies it and says so in a toast.
 */
export function useShareLink() {
  const toast = useToastStore()

  async function share(url: string, title: string): Promise<void> {
    if (navigator.share) {
      try {
        await navigator.share({ title, url })
        return
      } catch (error) {
        if (error instanceof DOMException && error.name === 'AbortError') {
          return // The user closed the share sheet.
        }
      }
    }
    try {
      await navigator.clipboard.writeText(url)
      toast.show('success', 'common.linkCopied')
    } catch {
      toast.show('error', 'common.copyFailed')
    }
  }

  return { share }
}
