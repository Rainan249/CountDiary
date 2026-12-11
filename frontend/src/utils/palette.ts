import { reactive, watch } from 'vue'
import { isDark } from './theme'

const LIGHT_PALETTE = {
  ink: '#09090b',
  muted: '#71717a',
  axis: '#e4e4e7',
  grid: '#f4f4f5',
  surface: '#ffffff',
  brand: '#2563eb',
  brandBright: '#3b82f6',
  accent: '#dc2626',
  accentArea: 'rgba(37, 99, 235, 0.12)',
  income: '#d4d4d8',
  amber: '#10b981',
  brass: '#2563eb',
  tooltipBorder: '#e4e4e7',
  donut: ['#2563eb', '#18181b', '#10b981', '#f59e0b', '#8b5cf6', '#94a3b8'],
}

const DARK_PALETTE = {
  ink: '#f4f4f5',
  muted: '#a1a1aa',
  axis: '#27272a',
  grid: '#1f1f24',
  surface: '#111114',
  brand: '#60a5fa',
  brandBright: '#93c5fd',
  accent: '#f87171',
  accentArea: 'rgba(96, 165, 250, 0.18)',
  income: '#3f3f46',
  amber: '#34d399',
  brass: '#60a5fa',
  tooltipBorder: '#27272a',
  donut: ['#60a5fa', '#e4e4e7', '#34d399', '#fbbf24', '#a78bfa', '#71717a'],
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
