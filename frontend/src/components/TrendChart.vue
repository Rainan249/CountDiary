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
      borderColor: chartPalette.tooltipBorder,
      borderWidth: 1,
      padding: [10, 12],
      textStyle: { color: chartPalette.ink, fontSize: 12 },
      extraCssText: 'border-radius: 14px; box-shadow: 0 18px 40px -20px rgba(18,21,23,.35);',
      axisPointer: {
        type: 'line',
        lineStyle: { color: 'rgba(31, 94, 80, 0.28)', type: 'dashed' },
      },
      valueFormatter: (value) =>
        `¥${Number(value).toLocaleString('zh-CN', { maximumFractionDigits: 2 })}`,
    },
    grid: { left: 46, right: 14, top: 18, bottom: 24 },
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
        lineStyle: {
          width: 2.4,
          color: chartPalette.brand,
          shadowColor: 'rgba(31, 94, 80, 0.24)',
          shadowBlur: 12,
          shadowOffsetY: 6,
        },
        itemStyle: { color: chartPalette.brand },
        areaStyle: {
          color: {
            type: 'linear',
            x: 0,
            y: 0,
            x2: 0,
            y2: 1,
            colorStops: [
              { offset: 0, color: 'rgba(31, 94, 80, 0.26)' },
              { offset: 0.62, color: 'rgba(31, 94, 80, 0.07)' },
              { offset: 1, color: 'rgba(31, 94, 80, 0)' },
            ],
          },
        },
      },
    ],
  }
})
</script>

<template>
  <BaseChart :option="option" :empty="store.trend.length === 0" height="100%" />
</template>
