<script setup lang="ts">
import { onBeforeUnmount, onMounted, reactive } from 'vue'
import LoginMascots from '@/components/LoginMascots.vue'

const state = reactive({
  visible: false,
  left: 0,
  top: 0,
  width: 280,
  zIndex: 2050,
})

let observer: MutationObserver | null = null
let rafId: number | null = null
let pollTimer: number | null = null
let settleUntil = 0
let lastDialogEl: Element | null = null

function isElementVisible(el: HTMLElement | null): boolean {
  if (!el) return false
  const style = window.getComputedStyle(el)
  return style.display !== 'none' && style.visibility !== 'hidden'
}

function findTopmostDialog(): { overlay: HTMLElement | null; dialog: HTMLElement } | null {
  const dialogs = Array.from(
    document.querySelectorAll<HTMLElement>('.el-dialog, .el-message-box'),
  )
  let best: { overlay: HTMLElement | null; dialog: HTMLElement; z: number } | null = null

  for (const dialog of dialogs) {
    const overlay = dialog.closest<HTMLElement>('.el-overlay')
    if (overlay && !isElementVisible(overlay)) continue
    if (!isElementVisible(dialog)) continue

    const rect = dialog.getBoundingClientRect()
    if (rect.width === 0 || rect.height === 0) continue

    const zSource = overlay
      ? window.getComputedStyle(overlay).zIndex
      : window.getComputedStyle(dialog).zIndex
    const z = Number.parseInt(zSource || '2000', 10) || 2000
    if (!best || z >= best.z) {
      best = { overlay, dialog, z }
    }
  }

  return best ? { overlay: best.overlay, dialog: best.dialog } : null
}

function updatePosition(): void {
  const found = findTopmostDialog()
  if (!found) {
    state.visible = false
    lastDialogEl = null
    return
  }

  if (found.dialog !== lastDialogEl) {
    lastDialogEl = found.dialog
    settleUntil = performance.now() + 450
  }

  const rect = found.dialog.getBoundingClientRect()
  const zSource = found.overlay
    ? window.getComputedStyle(found.overlay).zIndex
    : window.getComputedStyle(found.dialog).zIndex
  const overlayZ = Number.parseInt(zSource || '2000', 10) || 2000
  const width = Math.min(300, Math.max(200, rect.width * 0.72))
  const height = width * (142 / 360)

  state.visible = true
  state.width = Math.round(width)
  state.left = Math.round(rect.left + rect.width / 2)
  state.top = Math.round(Math.max(2, rect.top - height + 4))
  state.zIndex = overlayZ + 5
}

function scheduleUpdate(): void {
  if (rafId !== null) return
  rafId = window.requestAnimationFrame(() => {
    rafId = null
    updatePosition()
    if (performance.now() < settleUntil) {
      scheduleUpdate()
    }
  })
}

function triggerSettle(): void {
  settleUntil = performance.now() + 450
  scheduleUpdate()
}

onMounted(() => {
  observer = new MutationObserver(triggerSettle)
  observer.observe(document.body, {
    childList: true,
    subtree: true,
    attributes: true,
    attributeFilter: ['style', 'class', 'aria-hidden'],
  })
  window.addEventListener('resize', triggerSettle, { passive: true })
  window.addEventListener('scroll', triggerSettle, { passive: true, capture: true })
  window.addEventListener('click', triggerSettle, { passive: true, capture: true })
  window.addEventListener('transitionend', triggerSettle, { passive: true, capture: true })
  pollTimer = window.setInterval(updatePosition, 150)
  updatePosition()
})

onBeforeUnmount(() => {
  observer?.disconnect()
  window.removeEventListener('resize', triggerSettle)
  window.removeEventListener('scroll', triggerSettle, true)
  window.removeEventListener('click', triggerSettle, true)
  window.removeEventListener('transitionend', triggerSettle, true)
  if (pollTimer !== null) {
    window.clearInterval(pollTimer)
  }
  if (rafId !== null) {
    window.cancelAnimationFrame(rafId)
  }
})
</script>

<template>
  <div
    v-show="state.visible"
    class="global-dialog-mascots"
    :style="{
      left: `${state.left}px`,
      top: `${state.top}px`,
      width: `${state.width}px`,
      zIndex: state.zIndex,
    }"
    aria-hidden="true"
  >
    <LoginMascots eye-only />
  </div>
</template>

<style scoped>
.global-dialog-mascots {
  position: fixed;
  transform: translateX(-50%);
  pointer-events: none;
  user-select: none;
}

.global-dialog-mascots :deep(.login-mascots) {
  max-width: none;
  margin: 0;
}
</style>
