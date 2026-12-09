<script setup lang="ts">
import { computed } from 'vue'
import type { EChartsOption } from 'echarts'
import BaseChart from './BaseChart.vue'
import { useLedgerStore } from '@/stores/ledger'
import { chartPalette } from '@/utils/palette'

const store = useLedgerStore()
const isEmpty = computed(
  () =>
    store.comparison.length === 0 ||
    store.comparison.every((item) => item.budget === 0 && item.expense === 0),
)

const emit = defineEmits<{ select: [month: string] }>()

function onChartClick(payload: { dataIndex?: number }): void {
  if (typeof payload.dataIndex !== 'number') return
  const item = store.comparison[payload.dataIndex]
  if (item) emit('select', item.month)
}

const option = computed<EChartsOption>(() => ({
  tooltip: {
    trigger: 'axis',
    backgroundColor: chartPalette.surface,
    borderColor: chartPalette.tooltipBorder,
    borderWidth: 1,
    padding: [10, 12],
    textStyle: { color: chartPalette.ink, fontSize: 12 },
    extraCssText: 'border-radius: 14px; box-shadow: 0 18px 40px -20px rgba(18,14,9,.35);',
    axisPointer: { type: 'shadow', shadowStyle: { color: 'rgba(212, 175, 55, 0.08)' } },
    valueFormatter: (value) =>
      `¥${Number(value).toLocaleString('zh-CN', { maximumFractionDigits: 2 })}`,
  },
  legend: {
    top: 0,
    right: 0,
    itemWidth: 8,
    itemHeight: 8,
    icon: 'circle',
    textStyle: { color: chartPalette.muted, fontSize: 11 },
  },
  grid: { left: 46, right: 8, top: 34, bottom: 22 },
  xAxis: {
    type: 'category',
    data: store.comparison.map((item) => `${Number(item.month.slice(5))}月`),
    axisTick: { show: false },
    axisLine: { lineStyle: { color: chartPalette.axis } },
    axisLabel: { color: chartPalette.muted, fontSize: 11 },
  },
  yAxis: {
    type: 'value',
    splitLine: { lineStyle: { color: chartPalette.grid } },
    axisLabel: { color: chartPalette.muted, fontSize: 11, formatter: (value: number) => `¥${value}` },
  },
  series: [
    {
      name: '生活费',
      type: 'bar',
      data: store.comparison.map((item) => item.budget),
      barWidth: 9,
      barGap: '40%',
      cursor: 'pointer',
      itemStyle: {
        borderRadius: [4, 4, 0, 0],
        color: {
          type: 'linear',
          x: 0,
          y: 0,
          x2: 0,
          y2: 1,
          colorStops: [
            { offset: 0, color: '#c9bda6' },
            { offset: 1, color: '#efe8da' },
          ],
        },
      },
    },
    {
      name: '支出',
      type: 'bar',
      data: store.comparison.map((item) => item.expense),
      barWidth: 9,
      cursor: 'pointer',
      itemStyle: {
        borderRadius: [4, 4, 0, 0],
        color: {
          type: 'linear',
          x: 0,
          y: 0,
          x2: 0,
          y2: 1,
          colorStops: [
            { offset: 0, color: '#b8860b' },
            { offset: 1, color: '#e5c158' },
          ],
        },
      },
    },
  ],
}))
</script>

<template>
  <BaseChart
    :option="option"
    :empty="isEmpty"
    height="100%"
    @chart-click="onChartClick"
  />
</template>
