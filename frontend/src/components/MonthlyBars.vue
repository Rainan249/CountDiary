<script setup lang="ts">
import { computed } from 'vue'
import type { EChartsOption } from 'echarts'
import BaseChart from './BaseChart.vue'
import { useLedgerStore } from '@/stores/ledger'
import { chartPalette } from '@/utils/palette'

const store = useLedgerStore()

const option = computed<EChartsOption>(() => ({
  tooltip: { trigger: 'axis' },
  legend: {
    top: 0,
    right: 0,
    itemWidth: 10,
    itemHeight: 10,
    textStyle: { color: chartPalette.muted, fontSize: 12 },
  },
  grid: { left: 44, right: 10, top: 34, bottom: 24 },
  xAxis: {
    type: 'category',
    data: store.comparison.map((item) => `${Number(item.month.slice(5))}月`),
    axisTick: { show: false },
    axisLine: { lineStyle: { color: chartPalette.axis } },
    axisLabel: { color: chartPalette.muted },
  },
  yAxis: {
    type: 'value',
    splitLine: { lineStyle: { color: chartPalette.grid } },
    axisLabel: { color: chartPalette.muted, formatter: (value: number) => `¥${value}` },
  },
  series: [
    {
      name: '支出',
      type: 'bar',
      data: store.comparison.map((item) => item.expense),
      barWidth: 10,
      itemStyle: { color: chartPalette.brand, borderRadius: [4, 4, 0, 0] },
    },
    {
      name: '收入',
      type: 'bar',
      data: store.comparison.map((item) => item.income),
      barWidth: 10,
      itemStyle: { color: chartPalette.income, borderRadius: [4, 4, 0, 0] },
    },
  ],
}))
</script>

<template>
  <BaseChart :option="option" :empty="store.comparison.length === 0" height="210px" />
</template>
