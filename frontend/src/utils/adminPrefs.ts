import { reactive } from 'vue'
import type { AdminSortField } from '@/types'

export type AdminPageSize = 10 | 20 | 50
export type AdminRefreshSeconds = 0 | 15 | 30 | 60

export interface AdminPrefs {
  pageSize: AdminPageSize
  sortBy: AdminSortField
  sortOrder: 'asc' | 'desc'
  autoRefreshSeconds: AdminRefreshSeconds
}

const STORAGE_KEY = 'student_ledger:admin-prefs'
const PAGE_SIZES: AdminPageSize[] = [10, 20, 50]
const SORT_FIELDS: AdminSortField[] = ['lastActiveAt', 'activeDays', 'streakDays']
const SORT_ORDERS: Array<AdminPrefs['sortOrder']> = ['asc', 'desc']
const REFRESH_SECONDS: AdminRefreshSeconds[] = [0, 15, 30, 60]

export const ADMIN_PAGE_SIZE_OPTIONS = PAGE_SIZES
export const ADMIN_REFRESH_OPTIONS: Array<{ value: AdminRefreshSeconds; label: string }> = [
  { value: 0, label: '关闭' },
  { value: 15, label: '每 15 秒' },
  { value: 30, label: '每 30 秒' },
  { value: 60, label: '每 60 秒' },
]

const DEFAULT_PREFS: AdminPrefs = {
  pageSize: 10,
  sortBy: 'lastActiveAt',
  sortOrder: 'desc',
  autoRefreshSeconds: 0,
}

export const adminPrefs = reactive<AdminPrefs>({ ...DEFAULT_PREFS })

let loaded = false

function isPageSize(value: unknown): value is AdminPageSize {
  return PAGE_SIZES.includes(value as AdminPageSize)
}

function isSortField(value: unknown): value is AdminSortField {
  return SORT_FIELDS.includes(value as AdminSortField)
}

function sanitize(input: Partial<AdminPrefs>): AdminPrefs {
  return {
    pageSize: isPageSize(input.pageSize) ? input.pageSize : DEFAULT_PREFS.pageSize,
    sortBy: isSortField(input.sortBy) ? input.sortBy : DEFAULT_PREFS.sortBy,
    sortOrder: SORT_ORDERS.includes(input.sortOrder as AdminPrefs['sortOrder'])
      ? (input.sortOrder as AdminPrefs['sortOrder'])
      : DEFAULT_PREFS.sortOrder,
    autoRefreshSeconds: REFRESH_SECONDS.includes(input.autoRefreshSeconds as AdminRefreshSeconds)
      ? (input.autoRefreshSeconds as AdminRefreshSeconds)
      : DEFAULT_PREFS.autoRefreshSeconds,
  }
}

function persist(): void {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(adminPrefs))
  } catch {
    // 隐私模式下仅保留内存态
  }
}

export function loadAdminPrefs(): void {
  if (loaded) return
  loaded = true
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return
    const parsed = JSON.parse(raw) as Partial<AdminPrefs>
    Object.assign(adminPrefs, sanitize(parsed))
  } catch {
    // 忽略损坏的本地配置
  }
}

export function saveAdminPrefs(next: Partial<AdminPrefs>): void {
  Object.assign(adminPrefs, sanitize({ ...adminPrefs, ...next }))
  persist()
}
