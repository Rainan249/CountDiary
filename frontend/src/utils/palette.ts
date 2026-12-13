import { reactive, watch } from 'vue'
import { isDark } from './theme'

const LIGHT_PALETTE = {
  ink: '#222322',
  muted: '#696457',
  axis: '#d9d2bd',
  grid: '#e8e2d0',
  surface: '#fdfcf7',
  brand: '#222322',
  brandBright: '#46637a',
  accent: '#b4533c',
  accentArea: 'rgba(248, 224, 152, 0.36)',
  income: '#d9d2bd',
  amber: '#46637a',
  brass: '#f8e098',
  tooltipBorder: '#d9d2bd',
  donut: ['#46637a', '#d3a48c', '#9daab4', '#e9d08a', '#b7a0ab', '#aeaa82'],
}

const DARK_PALETTE = {
  ink: '#efe8d6',
  muted: '#a69f8e',
  axis: '#3e3932',
  grid: '#332e29',
  surface: '#2e2a26',
  brand: '#efe8d6',
  brandBright: '#82a4bf',
  accent: '#d4765f',
  accentArea: 'rgba(248, 224, 152, 0.16)',
  income: '#4a443c',
  amber: '#82a4bf',
  brass: '#f8e098',
  tooltipBorder: '#3e3932',
  donut: ['#82a4bf', '#d3a48c', '#9daab4', '#e9d08a', '#b7a0ab', '#aeaa82'],
}

/**
 * ECharts 无法解析 CSS 变量，图表颜色在此集中维护并随浅/深色模式响应切换。
 */
export const chartPalette = reactive({ ...LIGHT_PALETTE })

watch(
  isDark,
  (dark) => {
    Object.assign(chartPalette, dark ? DARK_PALETTE : LIGHT_PALETTE)
  },
  { immediate: true },
)
