import { reactive, watch } from 'vue'
import { isDark } from './theme'

const LIGHT_PALETTE = {
  ink: '#222322',
  muted: '#696457',
  axis: '#d9d2bd',
  grid: '#e8e2d0',
  surface: '#fdfcf7',
  brand: '#222322',
  brandBright: '#356891',
  accent: '#b4533c',
  accentArea: 'rgba(248, 224, 152, 0.36)',
  income: '#d9d2bd',
  amber: '#356891',
  brass: '#f8e098',
  tooltipBorder: '#d9d2bd',
  donut: ['#356891', '#d47a55', '#e5b94e', '#588c79', '#9b6b83', '#969066'],
}

const DARK_PALETTE = {
  ink: '#efe8d6',
  muted: '#a69f8e',
  axis: '#3e3932',
  grid: '#332e29',
  surface: '#2e2a26',
  brand: '#efe8d6',
  brandBright: '#8cb8db',
  accent: '#d4765f',
  accentArea: 'rgba(248, 224, 152, 0.16)',
  income: '#4a443c',
  amber: '#8cb8db',
  brass: '#f8e098',
  tooltipBorder: '#3e3932',
  donut: ['#6fa3cc', '#df8b67', '#ecc668', '#6ea893', '#ba89a1', '#b4ae82'],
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
