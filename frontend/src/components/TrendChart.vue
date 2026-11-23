<script setup lang="ts">
import { computed } from 'vue'
import type { EChartsOption } from 'echarts'
import BaseChart from './BaseChart.vue'
import { useLedgerStore } from '@/stores/ledger'
import { chartPalette } from '@/utils/palette'

const store = useLedgerStore()

const option = computed<EChartsOption>(() => {
  const data = store.trend
  return {
    tooltip: {
      trigger: 'axis',
      backgroundColor: chartPalette.surface,
      borderColor: chartPalette.axis,
      textStyle: { color: chartPalette.ink, fontSize: 12 },
    },
    grid: { left: 44, right: 16, top: 20, bottom: 26 },
    xAxis: {
      type: 'category',
      data: data.map((item) => item.date.slice(5)),
      boundaryGap: false,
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
        name: '支出',
        type: 'line',
        data: data.map((item) => item.amount),
        smooth: true,
        symbol: 'none',
        lineStyle: { width: 2, color: chartPalette.brand },
        itemStyle: { color: chartPalette.brand },
        areaStyle: { color: chartPalette.accentArea },
      },
    ],
  }
})
</script>

<template>
  <BaseChart :option="option" :empty="store.trend.length === 0" height="100%" />
</template>
