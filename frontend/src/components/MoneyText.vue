<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { formatMoney } from '@/utils/format'

const props = withDefaults(
  defineProps<{
    value?: number | null
    /** 显式符号；缺省时负数自动显示为 - */
    sign?: string
    symbol?: string
  }>(),
  {
    value: 0,
    symbol: '¥',
  },
)

const numericTarget = computed(() => {
  const n = Number(props.value ?? 0)
  return Number.isFinite(n) ? n : 0
})

const displayValue = ref(numericTarget.value)
let rafId: number | null = null

function stopTween(): void {
  if (rafId !== null) {
    cancelAnimationFrame(rafId)
    rafId = null
  }
}

watch(numericTarget, (next, prev) => {
  stopTween()
  const from = typeof prev === 'number' && Number.isFinite(prev) ? displayValue.value : next
  if (
    Math.abs(next - from) < 0.005 ||
    (typeof window !== 'undefined' && window.matchMedia?.('(prefers-reduced-motion: reduce)').matches)
  ) {
    displayValue.value = next
    return
  }

  const duration = 380
  const startTime = performance.now()

  const tick = (now: number) => {
    const progress = Math.min((now - startTime) / duration, 1)
    const eased = 1 - Math.pow(1 - progress, 3)
    displayValue.value = from + (next - from) * eased
    if (progress < 1) {
      rafId = requestAnimationFrame(tick)
    } else {
      displayValue.value = next
      rafId = null
    }
  }

  rafId = requestAnimationFrame(tick)
})

onBeforeUnmount(stopTween)

const resolvedSign = computed(() => props.sign ?? (numericTarget.value < 0 ? '-' : ''))
const amountText = computed(() => formatMoney(Math.abs(displayValue.value)))
</script>

<template>
  <span class="money money-text">
    <span v-if="resolvedSign" class="money-sign">{{ resolvedSign }}</span>
    <span v-if="symbol" class="money-symbol">{{ symbol }}</span>
    <span class="money-amount">{{ amountText }}</span>
  </span>
</template>
