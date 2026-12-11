<script setup lang="ts">
import { computed } from 'vue'
import type { EChartsOption } from 'echarts'
import BaseChart from './BaseChart.vue'
import MoneyText from './MoneyText.vue'
import { useLedgerStore } from '@/stores/ledger'
import { formatMoney } from '@/utils/format'
import { chartPalette } from '@/utils/palette'

interface DonutSlice {
  categoryId: number | null
  categoryName: string
  totalAmount: number
  expenseRatio: number
}

const store = useLedgerStore()
const slices = computed<DonutSlice[]>(() => {
  const top = store.ranking.slice(0, 4).map((item) => ({
    categoryId: item.categoryId,
    categoryName: item.categoryName,
    totalAmount: item.totalAmount,
    expenseRatio: item.expenseRatio,
  }))
  if (store.ranking.length <= 4) return top
  const rest = store.ranking.slice(4)
  const otherAmount = Number(rest.reduce((sum, item) => sum + item.totalAmount, 0).toFixed(2))
  const otherRatio = Number(rest.reduce((sum, item) => sum + item.expenseRatio, 0).toFixed(2))
  if (otherAmount <= 0) return top
  return [
    ...top,
    {
      categoryId: null,
      categoryName: '其他',
      totalAmount: otherAmount,
      expenseRatio: otherRatio,
    },
  ]
})
const totalExpense = computed(() => store.overview?.totalExpense ?? 0)
const seriesColors = computed(() => chartPalette.donut)
const emit = defineEmits<{ select: [categoryId: number] }>()

function escapeHtml(value: string): string {
  const entities: Record<string, string> = {
    '&': '&amp;',
    '<': '&lt;',
    '>': '&gt;',
    '"': '&quot;',
    "'": '&#39;',
  }
  return value.replace(/[&<>"']/g, (char) => entities[char] ?? char)
}

function seriesColor(index: number): string {
  return seriesColors.value[index % seriesColors.value.length] ?? chartPalette.brand
}

function selectCategory(categoryId: number): void {
  emit('select', categoryId)
}

function onChartClick(payload: { dataIndex?: number; name?: string }): void {
  const byIndex =
    typeof payload.dataIndex === 'number' ? slices.value[payload.dataIndex] : undefined
  const item = byIndex ?? slices.value.find((entry) => entry.categoryName === payload.name)
  if (item && item.categoryId !== null) selectCategory(item.categoryId)
}

const option = computed<EChartsOption>(() => ({
  tooltip: {
    trigger: 'item',
    backgroundColor: chartPalette.surface,
    borderColor: chartPalette.tooltipBorder,
    borderWidth: 1,
    padding: [10, 12],
    textStyle: { color: chartPalette.ink, fontSize: 12 },
    extraCssText: 'border-radius: 10px; box-shadow: 0 12px 28px -12px rgba(9,9,11,.18);',
    formatter: (params: unknown) => {
      const item = params as { name?: string; value?: unknown; percent?: number; dataIndex?: number }
      const slice = typeof item.dataIndex === 'number' ? slices.value[item.dataIndex] : undefined
      const ratio = slice ? slice.expenseRatio : Number(item.percent ?? 0)
      const ratioText = Number.isFinite(ratio) ? Number(ratio.toFixed(2)) : 0
      return (
        `<div style="color:${chartPalette.muted};font-size:11px;">${escapeHtml(String(item.name ?? ''))}</div>` +
        `<div style="margin-top:3px;font-weight:600;">` +
        `<span style="opacity:.42;font-size:11px;margin-right:2px;">¥</span>` +
        `${formatMoney(Number(item.value ?? 0))}` +
        `<span style="opacity:.5;margin-left:8px;font-weight:500;">${ratioText}%</span>` +
        `</div>`
      )
    },
  },
  series: [
    {
      type: 'pie',
      radius: ['60%', '82%'],
      center: ['50%', '50%'],
      avoidLabelOverlap: true,
      cursor: 'pointer',
      label: { show: false },
      labelLine: { show: false },
      itemStyle: {
        borderColor: chartPalette.surface,
        borderWidth: 3,
        borderRadius: 3,
      },
      emphasis: {
        scale: true,
        scaleSize: 5,
        itemStyle: {
          shadowBlur: 18,
          shadowColor: 'rgba(18, 21, 23, 0.18)',
        },
      },
      animationDuration: 700,
      animationEasing: 'cubicOut',
      data: slices.value.map((item, index) => ({
        name: item.categoryName,
        value: item.totalAmount,
        itemStyle: { color: seriesColor(index) },
      })),
    },
  ],
}))
</script>

<template>
  <div class="donut-layout">
    <div class="donut-chart">
      <BaseChart
        :option="option"
        :empty="slices.length === 0"
        height="100%"
        @chart-click="onChartClick"
      />
      <div v-if="slices.length" class="donut-center">
        <span class="donut-center-label">本月支出</span>
        <MoneyText :value="totalExpense" class="donut-center-value" />
      </div>
    </div>
    <ul v-if="slices.length" class="donut-list">
      <li
        v-for="(item, index) in slices"
        :key="item.categoryId ?? 'other'"
        :class="{ 'is-link': item.categoryId !== null }"
        :role="item.categoryId !== null ? 'button' : undefined"
        :tabindex="item.categoryId !== null ? 0 : undefined"
        :title="item.categoryId !== null ? `预览「${item.categoryName}」账单` : '其余分类合并汇总'"
        @click="item.categoryId !== null && selectCategory(item.categoryId)"
        @keydown.enter="item.categoryId !== null && selectCategory(item.categoryId)"
      >
        <span class="dot" :style="{ background: seriesColor(index) }" />
        <span class="donut-name">{{ item.categoryName }}</span>
        <MoneyText :value="item.totalAmount" class="donut-value" />
      </li>
    </ul>
  </div>
</template>

<style scoped>
.donut-chart {
  position: relative;
  flex: 1;
  min-height: 0;
}

.donut-center {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
  pointer-events: none;
}

.donut-center-label {
  font-size: 10px;
  letter-spacing: 0.02em;
  color: var(--muted);
}

.donut-center-value {
  font-family: var(--font-display);
  font-size: 16px;
  font-weight: 600;
  letter-spacing: -0.02em;
  color: var(--ink);
}

.donut-center-value :deep(.money-symbol) {
  font-size: 0.66em;
  opacity: 0.38;
}
</style>
