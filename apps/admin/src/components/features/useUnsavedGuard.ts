import { onBeforeUnmount, onMounted } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'

export interface UnsavedGuardOptions {
  /** True when the form differs from the last loaded/saved server state. */
  isDirty: () => boolean
  /** True while a request is in flight (save/delete). */
  isBusy: () => boolean
  /** False when the session is gone; then leaving without a prompt is allowed. */
  isActive: () => boolean
  busyMessage: () => string
  title: () => string
  message: () => string
  confirmText: () => string
  cancelText: () => string
}

/**
 * Protects unsaved form input on navigation (leave and same-route parameter changes) and page unload.
 * Mirrors the behaviour of the article editor and settings page so all feature editors behave alike.
 */
export function useUnsavedGuard(options: UnsavedGuardOptions) {
  let bypass = false

  function confirmDiscard(): Promise<boolean> {
    return ElMessageBox.confirm(options.message(), options.title(), {
      type: 'warning',
      confirmButtonText: options.confirmText(),
      cancelButtonText: options.cancelText(),
      distinguishCancelAndClose: true,
      closeOnClickModal: false,
      autofocus: false,
    })
      .then(() => true)
      .catch(() => false)
  }

  function guard(): boolean | Promise<boolean> {
    if (bypass) return true
    const sessionGone = !options.isActive()
    if (options.isBusy() && !sessionGone) {
      ElMessage.warning(options.busyMessage())
      return false
    }
    if (!options.isDirty() || sessionGone) return true
    return confirmDiscard()
  }

  function handleBeforeUnload(event: BeforeUnloadEvent): void {
    if (!options.isDirty()) return
    event.preventDefault()
    event.returnValue = ''
  }

  onMounted(() => {
    window.addEventListener('beforeunload', handleBeforeUnload)
  })

  onBeforeUnmount(() => {
    window.removeEventListener('beforeunload', handleBeforeUnload)
  })

  onBeforeRouteLeave(() => guard())
  onBeforeRouteUpdate(() => guard())

  /** Runs a navigation that should not trigger the unsaved prompt (e.g. after a successful save). */
  async function runBypassed(action: () => Promise<unknown> | unknown): Promise<void> {
    bypass = true
    try {
      await action()
    } finally {
      bypass = false
    }
  }

  return { confirmDiscard, runBypassed }
}
