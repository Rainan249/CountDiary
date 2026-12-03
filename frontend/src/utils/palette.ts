/**
 * ECharts 无法解析 CSS 变量，图表颜色在此集中维护。
 * 与 src/assets/main.css 中的设计令牌保持同名对应：
 * ink / muted / axis / grid / surface / brand / brass / amber
 */
export const chartPalette = {
  ink: '#15181a',
  muted: '#6f7577',
  axis: '#e3e5dd',
  grid: '#eef0e9',
  surface: '#ffffff',
  brand: '#1f5e50',
  brandBright: '#2f7d6a',
  accent: '#c2453a',
  accentArea: 'rgba(31, 94, 80, 0.08)',
  income: '#a9aea6',
  amber: '#ac7020',
  brass: '#c2995f',
  tooltipBorder: '#e3e5dd',
  donut: ['#1f5e50', '#4b8578', '#c2995f', '#a8ada4'],
} as const
