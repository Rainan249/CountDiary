<script setup lang="ts">
import { computed } from 'vue'
import type { EChartsOption } from 'echarts'
import BaseChart from './BaseChart.vue'
import MoneyText from './MoneyText.vue'
import { useLedgerStore } from '@/stores/ledger'
import { formatMoney } from '@/utils/format'
import { chartPalette } from '@/utils/palette'

const store = useLedgerStore()
const topItems = computed(() => store.ranking.slice(0, 4))
const totalExpense = computed(() => store.overview?.totalExpense ?? 0)
const seriesColors = chartPalette.donut
const emit = defineEmits<{ select: [categoryId: number] }>()

function seriesColor(index: number): string {
  return seriesColors[index % seriesColors.length] ?? chartPalette.brand
}

function selectCategory(categoryId: number): void {
  emit('select', categoryId)
}

function onChartClick(payload: { dataIndex?: number; name?: string }): void {
  const byIndex =
    typeof payload.dataIndex === 'number' ? topItems.value[payload.dataIndex] : undefined
  const item = byIndex ?? topItems.value.find((entry) => entry.categoryName === payload.name)
  if (item) selectCategory(item.categoryId)
}

const option = computed<EChartsOption>(() => ({
  tooltip: {
    trigger: 'item',
    backgroundColor: chartPalette.surface,
    borderColor: chartPalette.tooltipBorder,
    borderWidth: 1,
    padding: [10, 12],
    textStyle: { color: chartPalette.ink, fontSize: 12 },
    extraCssText: 'border-radius: 14px; box-shadow: 0 18px 40px -20px rgba(18,21,23,.35);',
    formatter: (params: unknown) => {
      const item = params as { name?: string; value?: unknown; percent?: number }
      return (
        `<div style="color:#6f7577;font-size:11px;">${item.name ?? ''}</div>` +
        `<div style="margin-top:3px;font-weight:600;">` +
        `<span style="opacity:.42;font-size:11px;margin-right:2px;">¥</span>` +
        `${formatMoney(Number(item.value ?? 0))}` +
        `<span style="opacity:.5;margin-left:8px;font-weight:500;">${item.percent ?? 0}%</span>` +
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
      data: topItems.value.map((item, index) => ({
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
        :empty="topItems.length === 0"
        height="100%"
        @chart-click="onChartClick"
      />
      <div v-if="topItems.length" class="donut-center">
        <span class="donut-center-label">本月支出</span>
        <MoneyText :value="totalExpense" class="donut-center-value" />
      </div>
    </div>
    <ul v-if="topItems.length" class="donut-list">
      <li
        v-for="(item, index) in topItems"
        :key="item.categoryId"
        class="is-link"
        role="button"
        tabindex="0"
        :title="`预览「${item.categoryName}」账单`"
        @click="selectCategory(item.categoryId)"
        @keydown.enter="selectCategory(item.categoryId)"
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
