<script setup lang="ts">
import { computed } from 'vue'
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

const resolvedSign = computed(() => props.sign ?? (Number(props.value) < 0 ? '-' : ''))
const amountText = computed(() => formatMoney(Math.abs(Number(props.value ?? 0))))
</script>

<template>
  <span class="money money-text">
    <span v-if="resolvedSign" class="money-sign">{{ resolvedSign }}</span>
    <span v-if="symbol" class="money-symbol">{{ symbol }}</span>
    <span class="money-amount">{{ amountText }}</span>
  </span>
</template>
