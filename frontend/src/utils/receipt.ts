import { onBeforeUnmount, ref, watch, type Ref } from 'vue'
import { recordApi } from '@/api'

const ALLOWED_TYPES = new Set(['image/jpeg', 'image/jpg', 'image/png', 'image/webp'])
const ALLOWED_EXT_PATTERN = /\.(jpe?g|png|webp)$/i
export const RECEIPT_MAX_BYTES = 5 * 1024 * 1024

/** 前端上传前校验：格式仅限 jpg/jpeg/png/webp 且 <= 5MB */
export function validateReceiptFile(file: File): string | null {
  const validExt = ALLOWED_EXT_PATTERN.test(file.name)
  const validMime = !file.type || ALLOWED_TYPES.has(file.type.toLowerCase())
  if (!validExt || !validMime) {
    return '仅支持 JPG、JPEG、PNG、WEBP 格式的图片'
  }
  if (file.size <= 0) {
    return '所选图片为空，请重新选择'
  }
  if (file.size > RECEIPT_MAX_BYTES) {
    return '图片大小不能超过 5MB'
  }
  return null
}

/**
 * 通过携带 Bearer Token 的 Axios requestBlob 拉取凭证图片并转为 ObjectURL，
 * 在路径变化或组件卸载时自动 revokeObjectURL 防止内存泄漏。
 */
export function useReceiptImage(receiptPath: Ref<string | null | undefined>, enabled?: Ref<boolean>) {
  const objectUrl = ref<string | null>(null)
  const loading = ref(false)
  const error = ref(false)
  let loadSeq = 0

  function revokeCurrent(): void {
    if (objectUrl.value) {
      URL.revokeObjectURL(objectUrl.value)
      objectUrl.value = null
    }
  }

  async function load(path: string | null | undefined): Promise<void> {
    const seq = ++loadSeq
    revokeCurrent()
    error.value = false
    if (!path || (enabled && !enabled.value)) {
      loading.value = false
      return
    }
    loading.value = true
    try {
      const blob = await recordApi.fetchReceiptBlob(path)
      if (seq !== loadSeq) return
      objectUrl.value = URL.createObjectURL(blob)
    } catch {
      if (seq === loadSeq) {
        error.value = true
      }
    } finally {
      if (seq === loadSeq) {
        loading.value = false
      }
    }
  }

  watch(
    () => [receiptPath.value, enabled ? enabled.value : true] as const,
    ([path, active]) => {
      void load(active ? path : null)
    },
    { immediate: true },
  )

  onBeforeUnmount(() => {
    loadSeq += 1
    revokeCurrent()
  })

  return {
    objectUrl,
    loading,
    error,
    reload: () => load(receiptPath.value),
  }
}
