let registered: Promise<boolean> | null = null

/** Production builds only: in development the worker would serve stale files. */
export function registerWorker(): void {
  if (import.meta.env.PROD && 'serviceWorker' in navigator) {
    registered = navigator.serviceWorker.register('/sw.js').then(
      () => true,
      () => false,
    )
  }
}

/** The running service worker, or `undefined` when there is none (development, old browser, private window). */
export async function activeWorker(): Promise<ServiceWorkerRegistration | undefined> {
  return (await registered) ? navigator.serviceWorker.ready : undefined
}
