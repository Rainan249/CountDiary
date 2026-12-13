<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts/core'
import type { EChartsType } from 'echarts/core'
import type { EChartsOption } from 'echarts'
import { BarChart, LineChart, PieChart } from 'echarts/charts'
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

echarts.use([BarChart, LineChart, PieChart, GridComponent, LegendComponent, TooltipComponent, CanvasRenderer])

const props = withDefaults(
  defineProps<{
    option: EChartsOption
    empty?: boolean
    height?: string
  }>(),
  {
    empty: false,
    height: '260px',
  },
)

const emit = defineEmits<{
  'chart-click': [payload: { dataIndex?: number; name?: string; seriesName?: string }]
  'chart-hover': [payload: { dataIndex?: number; name?: string; seriesName?: string }]
  'chart-out': []
}>()

const container = ref<HTMLDivElement | null>(null)
let chart: EChartsType | null = null
let observer: ResizeObserver | null = null

onMounted(() => {
  if (!container.value) return
  chart = echarts.init(container.value)
  chart.setOption(props.option)
  chart.on('click', (params) => {
    emit('chart-click', {
      dataIndex: typeof params.dataIndex === 'number' ? params.dataIndex : undefined,
      name: typeof params.name === 'string' ? params.name : undefined,
      seriesName: typeof params.seriesName === 'string' ? params.seriesName : undefined,
    })
  })
  chart.on('mouseover', (params) => {
    emit('chart-hover', {
      dataIndex: typeof params.dataIndex === 'number' ? params.dataIndex : undefined,
      name: typeof params.name === 'string' ? params.name : undefined,
      seriesName: typeof params.seriesName === 'string' ? params.seriesName : undefined,
    })
  })
  chart.on('mouseout', () => {
    emit('chart-out')
  })
  observer = new ResizeObserver(() => {
    if (container.value && container.value.clientWidth > 0 && container.value.clientHeight > 0) {
      chart?.resize()
    }
  })
  observer.observe(container.value)
})

watch(
  () => props.option,
  (option) => {
    chart?.setOption(option, true)
  },
  { deep: true },
)

onBeforeUnmount(() => {
  observer?.disconnect()
  chart?.dispose()
  chart = null
})
</script>

<template>
  <div class="base-chart" :style="{ height }">
    <div ref="container" class="base-chart-canvas"></div>
    <div v-if="empty" class="chart-empty">
      <svg
        class="chart-empty-icon"
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        stroke-width="1.5"
        stroke-linecap="round"
        stroke-linejoin="round"
        aria-hidden="true"
      >
        <path d="M3 3v18h18" />
        <path d="m7 15 4-4 3 3 5-6" />
      </svg>
      <span>暂无数据</span>
    </div>
  </div>
</template>
