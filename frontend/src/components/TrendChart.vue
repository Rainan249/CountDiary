<script setup lang="ts">
import { computed } from 'vue'
import type { EChartsOption } from 'echarts'
import BaseChart from './BaseChart.vue'
import { useLedgerStore } from '@/stores/ledger'
import { chartPalette } from '@/utils/palette'

const store = useLedgerStore()
const isEmpty = computed(
  () => store.trend.length === 0 || store.trend.every((item) => item.amount === 0),
)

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
      extraCssText: 'border-radius: 10px; box-shadow: 0 12px 28px -12px rgba(56,51,44,.18);',
      axisPointer: {
        type: 'line',
        lineStyle: { color: 'rgba(56, 51, 44, 0.28)', type: 'dashed' },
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
        showSymbol: true,
        symbol: 'circle',
        symbolSize: (value: number) => (value > 0 ? 9 : 5),
        lineStyle: {
          width: 2.2,
          color: chartPalette.brand,
          shadowColor: 'rgba(56, 51, 44, 0.14)',
          shadowBlur: 10,
          shadowOffsetY: 4,
        },
        itemStyle: {
          color: chartPalette.brand,
          borderColor: chartPalette.surface,
          borderWidth: 2,
        },
        emphasis: {
          scale: 1.45,
          itemStyle: {
            color: chartPalette.brandBright,
            borderColor: chartPalette.surface,
            borderWidth: 2.2,
          },
        },
        areaStyle: {
          color: {
            type: 'linear',
            x: 0,
            y: 0,
            x2: 0,
            y2: 1,
            colorStops: [
              { offset: 0, color: chartPalette.accentArea },
              { offset: 1, color: 'rgba(248, 224, 152, 0.01)' },
            ],
          },
        },
      },
    ],
  }
})
</script>

<template>
  <BaseChart :option="option" :empty="isEmpty" height="100%" />
</template>
