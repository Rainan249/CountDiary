<script setup lang="ts">
import { computed, ref } from 'vue'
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
const hoveredIndex = ref<number | null>(null)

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
const activeSlice = computed<DonutSlice | null>(() =>
  hoveredIndex.value !== null ? (slices.value[hoveredIndex.value] ?? null) : null,
)
const activeColor = computed(() =>
  hoveredIndex.value !== null ? seriesColor(hoveredIndex.value) : chartPalette.brandBright,
)

const emit = defineEmits<{ select: [categoryId: number | null] }>()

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

function formatRatio(ratio: number): string {
  if (!Number.isFinite(ratio)) return '0%'
  const rounded = Number(ratio.toFixed(1))
  return `${rounded}%`
}

function selectCategory(categoryId: number | null): void {
  emit('select', categoryId)
}

function onChartClick(payload: { dataIndex?: number; name?: string; seriesName?: string }): void {
  if (payload.seriesName && payload.seriesName !== 'main') return
  const byIndex =
    typeof payload.dataIndex === 'number' ? slices.value[payload.dataIndex] : undefined
  const item = byIndex ?? slices.value.find((entry) => entry.categoryName === payload.name)
  if (item) selectCategory(item.categoryId)
}

function onChartHover(payload: { dataIndex?: number; seriesName?: string }): void {
  if (payload.seriesName !== 'main') return
  if (typeof payload.dataIndex === 'number' && slices.value[payload.dataIndex]) {
    hoveredIndex.value = payload.dataIndex
  }
}

function onChartOut(): void {
  hoveredIndex.value = null
}

// 36 段外圈手账刻度虚线环数据
const OUTER_TICKS = Array.from({ length: 36 }, () => ({ value: 1 }))

const option = computed<EChartsOption>(() => ({
  tooltip: {
    trigger: 'item',
    backgroundColor: chartPalette.surface,
    borderColor: chartPalette.tooltipBorder,
    borderWidth: 1,
    padding: [10, 12],
    textStyle: { color: chartPalette.ink, fontSize: 12 },
    extraCssText: 'border-radius: 10px; box-shadow: 0 12px 28px -12px rgba(56,51,44,.18);',
    formatter: (params: unknown) => {
      const item = params as {
        name?: string
        value?: unknown
        percent?: number
        dataIndex?: number
        seriesName?: string
      }
      if (item.seriesName !== 'main') return ''
      const slice = typeof item.dataIndex === 'number' ? slices.value[item.dataIndex] : undefined
      const ratio = slice ? slice.expenseRatio : Number(item.percent ?? 0)
      const ratioText = Number.isFinite(ratio) ? Number(ratio.toFixed(1)) : 0
      return (
        `<div style="color:${chartPalette.muted};font-size:11px;">${escapeHtml(String(item.name ?? ''))}</div>` +
        `<div style="margin-top:3px;font-weight:600;">` +
        `<span style="opacity:.45;font-size:11px;margin-right:2px;">¥</span>` +
        `${formatMoney(Number(item.value ?? 0))}` +
        `<span style="opacity:.6;margin-left:8px;font-weight:500;">${ratioText}%</span>` +
        `</div>`
      )
    },
  },
  series: [
    // 外圈手账细刻度环
    {
      name: 'outer-ring',
      type: 'pie',
      radius: ['84%', '86%'],
      center: ['50%', '50%'],
      silent: true,
      tooltip: { show: false },
      label: { show: false },
      labelLine: { show: false },
      itemStyle: {
        color: chartPalette.axis,
        borderColor: chartPalette.surface,
        borderWidth: 2,
      },
      animation: false,
      data: OUTER_TICKS,
    },
    // 内圈暖纸微光底座环
    {
      name: 'inner-ring',
      type: 'pie',
      radius: ['46%', '51%'],
      center: ['50%', '50%'],
      silent: true,
      tooltip: { show: false },
      label: { show: false },
      labelLine: { show: false },
      itemStyle: {
        color: chartPalette.grid,
      },
      animation: false,
      data: [{ value: 1 }],
    },
    // 主环形扇区：饱满圆角 + 间距 + 外围简洁引导标签
    {
      name: 'main',
      type: 'pie',
      radius: ['55%', '79%'],
      center: ['50%', '50%'],
      padAngle: 3,
      avoidLabelOverlap: true,
      cursor: 'pointer',
      itemStyle: {
        borderColor: chartPalette.surface,
        borderWidth: 2,
        borderRadius: 7,
      },
      label: {
        show: true,
        position: 'outside',
        alignTo: 'none',
        distanceToLabelLine: 4,
        formatter: (params: unknown) => {
          const item = params as { name?: string; percent?: number; dataIndex?: number }
          const slice = typeof item.dataIndex === 'number' ? slices.value[item.dataIndex] : undefined
          const ratio = slice ? slice.expenseRatio : Number(item.percent ?? 0)
          if (ratio < 6) return ''
          return `{name|${item.name ?? ''}} {pct|${Number(ratio.toFixed(0))}%}`
        },
        rich: {
          name: {
            color: chartPalette.ink,
            fontSize: 11.5,
            fontWeight: 500,
          },
          pct: {
            color: chartPalette.muted,
            fontSize: 11,
            fontWeight: 600,
          },
        },
      },
      labelLine: {
        show: true,
        length: 10,
        length2: 12,
        smooth: 0.25,
        lineStyle: {
          color: chartPalette.axis,
          width: 1.2,
        },
      },
      emphasis: {
        scale: true,
        scaleSize: 6,
        itemStyle: {
          shadowBlur: 18,
          shadowColor: 'rgba(56, 51, 44, 0.22)',
        },
      },
      animationDuration: 720,
      animationEasing: 'cubicOut',
      data: slices.value.map((item, index) => ({
        name: item.categoryName,
        value: item.totalAmount,
        itemStyle: { color: seriesColor(index) },
        labelLine: { show: item.expenseRatio >= 6 },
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
        @chart-hover="onChartHover"
        @chart-out="onChartOut"
      />
      <div v-if="slices.length" class="donut-center">
        <template v-if="activeSlice">
          <span class="donut-center-pill" :style="{ color: activeColor }">
            <i class="donut-center-dot" :style="{ background: activeColor }" />
            {{ activeSlice.categoryName }}
          </span>
          <MoneyText :value="activeSlice.totalAmount" class="donut-center-value" />
          <span class="donut-center-ratio">{{ formatRatio(activeSlice.expenseRatio) }}</span>
        </template>
        <template v-else>
          <span class="donut-center-label">本月支出</span>
          <MoneyText :value="totalExpense" class="donut-center-value" />
          <span class="donut-center-sub">{{ slices.length }} 项分类</span>
        </template>
      </div>
    </div>

    <ul v-if="slices.length" class="donut-list">
      <li
        v-for="(item, index) in slices"
        :key="item.categoryId ?? 'other'"
        class="is-link"
        :class="{ 'is-hovered': hoveredIndex === index }"
        role="button"
        tabindex="0"
        :title="item.categoryId !== null ? `预览「${item.categoryName}」账单` : '预览「其余分类」合并账单'"
        @click="selectCategory(item.categoryId)"
        @keydown.enter="selectCategory(item.categoryId)"
        @mouseenter="hoveredIndex = index"
        @mouseleave="hoveredIndex = null"
      >
        <span class="dot" :style="{ background: seriesColor(index) }" />
        <span class="donut-name">{{ item.categoryName }}</span>
        <span class="donut-ratio">{{ formatRatio(item.expenseRatio) }}</span>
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
  font-size: 10.5px;
  letter-spacing: 0.02em;
  color: var(--muted);
}

.donut-center-pill {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 11px;
  font-weight: 600;
  max-width: 96px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.donut-center-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  flex-shrink: 0;
}

.donut-center-value {
  font-family: var(--font-display);
  font-size: 17px;
  font-weight: 700;
  letter-spacing: -0.025em;
  color: var(--ink);
}

.donut-center-value :deep(.money-symbol) {
  font-size: 0.64em;
  opacity: 0.42;
}

.donut-center-ratio {
  padding: 1px 7px;
  border-radius: 999px;
  background: var(--butter-soft);
  border: 1px solid var(--butter-line);
  color: var(--ink);
  font-size: 10px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.donut-center-sub {
  font-size: 10px;
  color: var(--muted-soft);
}

.donut-ratio {
  margin-left: auto;
  margin-right: 6px;
  padding: 1px 6px;
  border-radius: 999px;
  background: var(--surface-soft);
  color: var(--muted);
  font-size: 10.5px;
  font-weight: 500;
  font-variant-numeric: tabular-nums;
}

.donut-list li.is-hovered {
  background: var(--surface-soft);
}
</style>
