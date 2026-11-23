<script setup lang="ts">
import { computed } from 'vue'
import type { EChartsOption } from 'echarts'
import BaseChart from './BaseChart.vue'
import { useLedgerStore } from '@/stores/ledger'
import { formatMoney } from '@/utils/format'
import { chartPalette } from '@/utils/palette'

const store = useLedgerStore()
const topItems = computed(() => store.ranking.slice(0, 4))
const seriesColors = ['#4f46e5', '#818cf8', '#0d9488', '#94a3b8']
const emit = defineEmits<{ select: [categoryId: number] }>()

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
    formatter: '{b}<br/>¥{c}（{d}%）',
    backgroundColor: chartPalette.surface,
    borderColor: chartPalette.axis,
    textStyle: { color: chartPalette.ink, fontSize: 12 },
  },
  series: [
    {
      type: 'pie',
      radius: ['58%', '80%'],
      center: ['50%', '50%'],
      avoidLabelOverlap: true,
      cursor: 'pointer',
      label: { show: false },
      labelLine: { show: false },
      itemStyle: { borderColor: chartPalette.surface, borderWidth: 3 },
      data: topItems.value.map((item, index) => ({
        name: item.categoryName,
        value: item.totalAmount,
        itemStyle: { color: seriesColors[index % seriesColors.length] },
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
        <span class="dot" :style="{ background: seriesColors[index % seriesColors.length] }" />
        <span class="donut-name">{{ item.categoryName }}</span>
        <span class="donut-value">¥{{ formatMoney(item.totalAmount) }}</span>
      </li>
    </ul>
  </div>
</template>

<style scoped>
.donut-chart {
  flex: 1;
  min-height: 0;
}
</style>
