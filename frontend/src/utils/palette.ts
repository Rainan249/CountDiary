/**
 * ECharts 无法解析 CSS 变量，图表颜色在此集中维护。
 * 与 src/assets/main.css 中的 Linear Crisp Slate 设计令牌保持对应。
 */
export const chartPalette = {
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
} as const
