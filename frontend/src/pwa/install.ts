import { ref } from 'vue'

/** Chromium only; not in TypeScript's DOM types. */
interface BeforeInstallPromptEvent extends Event {
  prompt(): Promise<void>
}

let deferred: BeforeInstallPromptEvent | null = null

/** The browser is ready to install the app (Android and desktop Chromium). */
export const canInstall = ref(false)

/** Registered before the app mounts: the browser fires the event once, early. */
export function listenForInstallPrompt(): void {
  window.addEventListener('beforeinstallprompt', (event) => {
    event.preventDefault()
    deferred = event as BeforeInstallPromptEvent
    canInstall.value = true
  })
  window.addEventListener('appinstalled', forget)
}

/** Shows the browser's own dialog; it can be used once. */
export async function install(): Promise<void> {
  const event = deferred
  forget()
  await event?.prompt()
}

function forget(): void {
  deferred = null
  canInstall.value = false
}
