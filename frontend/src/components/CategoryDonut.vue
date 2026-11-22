<script setup lang="ts">
import { computed } from 'vue'
import type { EChartsOption } from 'echarts'
import BaseChart from './BaseChart.vue'
import { useLedgerStore } from '@/stores/ledger'
import { formatMoney } from '@/utils/format'
import { chartPalette } from '@/utils/palette'

const store = useLedgerStore()
const topItems = computed(() => store.ranking.slice(0, 6))

const option = computed<EChartsOption>(() => ({
  tooltip: {
    trigger: 'item',
    formatter: '{b}<br/>¥{c}（{d}%）',
  },
  series: [
    {
      type: 'pie',
      radius: ['56%', '78%'],
      center: ['50%', '50%'],
      avoidLabelOverlap: true,
      label: { show: false },
      labelLine: { show: false },
      itemStyle: { borderColor: chartPalette.surface, borderWidth: 3 },
      data: topItems.value.map((item) => ({
        name: item.categoryName,
        value: item.totalAmount,
        itemStyle: { color: item.color },
      })),
    },
  ],
}))
</script>

<template>
  <div class="donut-layout">
    <BaseChart :option="option" :empty="topItems.length === 0" height="252px" />
    <ul v-if="topItems.length" class="donut-list">
      <li v-for="item in topItems" :key="item.categoryId">
        <span class="dot" :style="{ background: item.color }" />
        <span class="donut-name">{{ item.categoryName }}</span>
        <span class="donut-value">¥{{ formatMoney(item.totalAmount) }}</span>
      </li>
    </ul>
  </div>
</template>
