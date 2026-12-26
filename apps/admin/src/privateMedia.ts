import { watch } from 'vue'
import type { useAuthStore } from '@/stores/auth'

// Image elements cannot attach a Bearer header. Retry only local media in an active session.
export function installMediaPreview(auth: ReturnType<typeof useAuthStore>) {
  const previews = new Map<HTMLImageElement, string>()
  function release(image: HTMLImageElement) {
    const url = previews.get(image)
    if (!url) return
    URL.revokeObjectURL(url)
    previews.delete(image)
    if (image.src === url) image.removeAttribute('src')
  }

  watch(() => auth.token, (token, _, cleanup) => {
    if (!token) return
    const controller = new AbortController()
    const { signal } = controller
    async function retry(event: Event) {
      const image = event.target
      if (!(image instanceof HTMLImageElement)) return
      const path = image.getAttribute('src')
      if (!path || !/^\/api\/v1\/media\/[a-f0-9]{32}$/.test(path)) return
      try {
        const res = await fetch(location.origin + path, {
          headers: { Authorization: `Bearer ${token}` },
          redirect: 'error', cache: 'no-store', signal,
        })
        if (!res.ok) return
        const blob = await res.blob()
        if (signal.aborted || !image.isConnected || image.getAttribute('src') !== path ||
            !['image/png', 'image/jpeg'].includes(blob.type)) return
        release(image)
        const url = URL.createObjectURL(blob)
        previews.set(image, url)
        image.src = url
      } catch { /* The original unavailable-image state remains visible. */ }
    }
    document.addEventListener('error', retry, { capture: true, signal })
    const observer = new MutationObserver(() => {
      for (const [image, url] of previews) {
        if (!image.isConnected || image.src !== url) release(image)
      }
    })
    observer.observe(document.body, { childList: true, subtree: true, attributes: true, attributeFilter: ['src'] })
    cleanup(() => {
      controller.abort()
      observer.disconnect()
      for (const image of previews.keys()) release(image)
    })
  }, { immediate: true, flush: 'sync' })
}
