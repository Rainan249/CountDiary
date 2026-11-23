/**
 * ECharts 无法解析 CSS 变量，图表颜色在此集中维护。
 * 与 src/assets/main.css 中的设计令牌保持同名对应：
 * ink / muted / axis / grid / surface / brand / income / amber
 */
export const chartPalette = {
  ink: '#111827',
  muted: '#6b7280',
  axis: '#e5e7eb',
  grid: '#f1f5f9',
  surface: '#ffffff',
  brand: '#4f46e5',
  accent: '#dc2626',
  accentArea: 'rgba(79, 70, 229, 0.08)',
  income: '#0d9488',
  amber: '#d97706',
} as const
