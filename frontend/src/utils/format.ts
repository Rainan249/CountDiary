import type { RecordSource } from '@/types'

const amountFormatter = new Intl.NumberFormat('zh-CN', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
})

export function formatMoney(value: number | null | undefined): string {
  return amountFormatter.format(value ?? 0)
}

export const SOURCE_LABELS: Record<RecordSource, string> = {
  0: '手动',
  1: '模板',
  2: 'AI',
}

export const SOURCE_TAG_TYPES: Record<RecordSource, 'primary' | 'warning' | 'success'> = {
  0: 'primary',
  1: 'warning',
  2: 'success',
}

export const ALERT_LABELS = {
  NONE: '未设置',
  NORMAL: '正常',
  WARNING: '预警',
  EXCEEDED: '超支',
} as const

export const ALERT_TAG_TYPES = {
  NONE: 'info',
  NORMAL: 'success',
  WARNING: 'warning',
  EXCEEDED: 'danger',
} as const
