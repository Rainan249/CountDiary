/**
 * ECharts 无法解析 CSS 变量，图表颜色在此集中维护。
 * 与 src/assets/main.css 中的设计令牌保持同名对应：
 * 松墨 ink / 苔纸 canvas / 松绿 brand / 朱柿 accent / 蜜蜡 amber / 灰蓝 blue
 */
export const chartPalette = {
  ink: '#1c2f28',
  muted: '#637169',
  axis: '#dde4dc',
  grid: '#eef2eb',
  surface: '#fcfdf9',
  brand: '#2a6552',
  accent: '#b94b33',
  accentArea: 'rgba(185, 75, 51, 0.12)',
  amber: '#c8952f',
} as const
