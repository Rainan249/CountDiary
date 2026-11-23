/**
 * ECharts 无法解析 CSS 变量，图表颜色在此集中维护。
 * 与 src/assets/main.css 中的设计令牌保持同名对应：
 * 墨紫 ink / 薰衣草 canvas / 品牌紫 brand / 暖橙 accent / 薄荷 income
 */
export const chartPalette = {
  ink: '#1f1a30',
  muted: '#8a829c',
  axis: '#e2d9f3',
  grid: '#f1ecfa',
  surface: '#ffffff',
  brand: '#6c3bf4',
  accent: '#f2a03d',
  accentArea: 'rgba(108, 59, 244, 0.10)',
  income: '#23b26d',
  amber: '#f2a03d',
} as const
