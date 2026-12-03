/**
 * ECharts 无法解析 CSS 变量，图表颜色在此集中维护。
 * 与 src/assets/main.css 中的设计令牌保持同名对应：
 * ink / muted / axis / grid / surface / brand / brass / amber
 */
export const chartPalette = {
  ink: '#171310',
  muted: '#7a7163',
  axis: '#e7dfcf',
  grid: '#f1eadb',
  surface: '#ffffff',
  brand: '#b8860b',
  brandBright: '#c8a96b',
  accent: '#b5483c',
  accentArea: 'rgba(212, 175, 55, 0.22)',
  income: '#d9c9a8',
  amber: '#d4af37',
  brass: '#d4af37',
  tooltipBorder: '#e7dfcf',
  donut: ['#b8860b', '#d4af37', '#e2c07d', '#8c672c', '#5c431b', '#f0dfc0'],
} as const
