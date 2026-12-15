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

function isElementLeaving(el: HTMLElement | null): boolean {
  if (!el) return false
  if (el.getAttribute('aria-hidden') === 'true') return true
  for (const cls of el.classList) {
    if (cls.includes('-leave-')) return true
  }
  return false
}

function isElementVisible(el: HTMLElement | null): boolean {
  if (!el) return false
  if (isElementLeaving(el)) return false
  const style = window.getComputedStyle(el)
  if (style.display === 'none' || style.visibility === 'hidden') return false
  const opacity = Number.parseFloat(style.opacity || '1')
  return !Number.isNaN(opacity) && opacity >= 0.15
}

function findTopmostDialog(): { overlay: HTMLElement | null; dialog: HTMLElement } | null {
  const dialogs = Array.from(
    document.querySelectorAll<HTMLElement>('.el-dialog, .el-message-box'),
  )
  let best: { overlay: HTMLElement | null; dialog: HTMLElement; z: number } | null = null

  for (const dialog of dialogs) {
    const overlay = dialog.closest<HTMLElement>('.el-overlay')
    const wrapper = dialog.closest<HTMLElement>('.el-overlay-dialog')
    if (overlay && !isElementVisible(overlay)) continue
    if (wrapper && !isElementVisible(wrapper)) continue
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
  const desiredWidth = Math.min(300, Math.max(200, rect.width * 0.72))
  // 顶部空间不足时等比缩小，保证三条鱼完整露出、鱼鳍始终搭在弹窗顶边
  const availableHeight = Math.max(0, rect.top + 2)
  const width = Math.min(desiredWidth, (availableHeight * 360) / 142)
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

function triggerImmediateAndSettle(): void {
  updatePosition()
  settleUntil = performance.now() + 450
  scheduleUpdate()
}

onMounted(() => {
  observer = new MutationObserver(triggerImmediateAndSettle)
  observer.observe(document.body, {
    childList: true,
    subtree: true,
    attributes: true,
    attributeFilter: ['style', 'class', 'aria-hidden'],
  })
  window.addEventListener('resize', triggerImmediateAndSettle, { passive: true })
  window.addEventListener('scroll', triggerImmediateAndSettle, { passive: true, capture: true })
  window.addEventListener('click', triggerImmediateAndSettle, { passive: true, capture: true })
  window.addEventListener('keydown', triggerImmediateAndSettle, { passive: true, capture: true })
  window.addEventListener('transitionstart', triggerImmediateAndSettle, {
    passive: true,
    capture: true,
  })
  window.addEventListener('transitionend', triggerImmediateAndSettle, {
    passive: true,
    capture: true,
  })
  pollTimer = window.setInterval(updatePosition, 150)
  updatePosition()
})

onBeforeUnmount(() => {
  observer?.disconnect()
  window.removeEventListener('resize', triggerImmediateAndSettle)
  window.removeEventListener('scroll', triggerImmediateAndSettle, true)
  window.removeEventListener('click', triggerImmediateAndSettle, true)
  window.removeEventListener('keydown', triggerImmediateAndSettle, true)
  window.removeEventListener('transitionstart', triggerImmediateAndSettle, true)
  window.removeEventListener('transitionend', triggerImmediateAndSettle, true)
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
    class="global-dialog-mascots"
    :class="{ 'is-visible': state.visible }"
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
  transform: translate(-50%, 6px);
  opacity: 0;
  visibility: hidden;
  pointer-events: none;
  user-select: none;
  transition:
    opacity 0.14s ease-out,
    transform 0.14s ease-out,
    visibility 0s linear 0.14s;
}

.global-dialog-mascots.is-visible {
  transform: translate(-50%, 0);
  opacity: 1;
  visibility: visible;
  transition:
    opacity 0.18s ease-out,
    transform 0.18s ease-out,
    visibility 0s linear 0s;
}

.global-dialog-mascots :deep(.login-mascots) {
  max-width: none;
  margin: 0;
}
</style>
