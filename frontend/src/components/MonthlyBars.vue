<script setup lang="ts">
import { computed } from 'vue'
import type { EChartsOption } from 'echarts'
import BaseChart from './BaseChart.vue'
import { useLedgerStore } from '@/stores/ledger'
import { chartPalette } from '@/utils/palette'

const store = useLedgerStore()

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
    borderColor: chartPalette.axis,
    textStyle: { color: chartPalette.ink, fontSize: 12 },
  },
  legend: {
    top: 0,
    right: 0,
    itemWidth: 8,
    itemHeight: 8,
    icon: 'circle',
    textStyle: { color: chartPalette.muted, fontSize: 11 },
  },
  grid: { left: 44, right: 8, top: 32, bottom: 22 },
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
      cursor: 'pointer',
      itemStyle: { color: chartPalette.income, borderRadius: [3, 3, 0, 0] },
    },
    {
      name: '支出',
      type: 'bar',
      data: store.comparison.map((item) => item.expense),
      barWidth: 9,
      cursor: 'pointer',
      itemStyle: { color: chartPalette.brand, borderRadius: [3, 3, 0, 0] },
    },
  ],
}))
</script>

<template>
  <BaseChart
    :option="option"
    :empty="store.comparison.length === 0"
    height="100%"
    @chart-click="onChartClick"
  />
</template>
