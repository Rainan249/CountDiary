import type { Category, RecordSource, RecordType, VaultGoalStatus, VaultRecordType, VaultSourceTag } from '@/types'
import { CATEGORY_SEED } from './category-data'
import { DEMO_NICKNAME, DEMO_PASSWORD, DEMO_USER_ID, DEMO_USERNAME } from './constants'
import { createSeedDb } from './seed'
import { currentMonth } from './date'

export interface MockUser {
  id: number
  username: string
  password: string
  nickname: string
  role: 0 | 1
  status: 0 | 1
  /** YYYY-MM-DD HH:mm:ss */
  lastActiveAt: string | null
  activeDays: number
  streakDays: number
  /** 旧版单目标金额，仅用于兼容迁移 */
  vaultGoal: number
  /** YYYY-MM-DD HH:mm:ss */
  createdAt: string
}

export interface StoredCategory extends Category {
  userId?: number | null
  isSystem?: number
}

export interface StoredRecord {
  id: number
  userId: number
  categoryId: number
  type: RecordType
  amount: number
  /** YYYY-MM-DD */
  recordDate: string
  remark: string
  moodTag?: string | null
  receiptPath?: string | null
  source: RecordSource
  deleted?: 0 | 1
  deletedAt?: string | null
  /** YYYY-MM-DD HH:mm:ss */
  createdAt: string
}

export interface StoredBudget {
  id: number
  userId: number
  /** YYYY-MM */
  targetMonth: string
  amount: number
}

export interface StoredTemplate {
  id: number
  userId: number
  categoryId: number
  title: string
  amount: number
  billingDay: number
  autoGenerate: 0 | 1
  lastGeneratedMonth: string | null
  remark: string
}

export interface StoredVaultGoal {
  id: number
  userId: number
  name: string
  targetAmount: number
  icon: string | null
  color: string | null
  sortOrder: number
  status: VaultGoalStatus
  /** YYYY-MM-DD HH:mm:ss */
  createdAt: string
  /** YYYY-MM-DD HH:mm:ss */
  updatedAt: string
}

export interface StoredVaultRecord {
  id: number
  userId: number
  /** 所属目标；历史数据为 null，读取时归入默认目标 */
  goalId: number | null
  type: VaultRecordType
  sourceTag: VaultSourceTag
  amount: number
  /** YYYY-MM-DD */
  recordDate: string
  /** 月末结余转入月份，用于幂等防重 */
  transferMonth: string | null
  remark: string
  /** YYYY-MM-DD HH:mm:ss */
  createdAt: string
}

export interface StoredReport {
  id: number
  userId: number
  /** YYYY-MM */
  targetMonth: string
  content: string
  /** YYYY-MM-DD HH:mm:ss */
  createdAt: string
}

export interface MockDb {
  version: 3
  /** 数据种子所属月份；跨月后自动重新播种，保证演示数据始终贴近“本月” */
  seedMonth: string
  categories: StoredCategory[]
  users: MockUser[]
  records: StoredRecord[]
  vaultGoals: StoredVaultGoal[]
  vaultRecords: StoredVaultRecord[]
  budgets: StoredBudget[]
  templates: StoredTemplate[]
  reports: StoredReport[]
  seq: {
    user: number
    record: number
    goal: number
    vault: number
    budget: number
    template: number
    report: number
  }
}

export { DEMO_USER_ID, DEMO_USERNAME, DEMO_PASSWORD, DEMO_NICKNAME }

const STORAGE_KEY = 'student_ledger:mock-db:v3'
let cache: MockDb | null = null

function storage(): Storage | null {
  try {
    return typeof localStorage === 'undefined' ? null : localStorage
  } catch {
    return null
  }
}

function load(): MockDb | null {
  const raw = storage()?.getItem(STORAGE_KEY)
  if (!raw) return null
  try {
    const parsed = JSON.parse(raw) as MockDb
    if (
      parsed?.version !== 3 ||
      !Array.isArray(parsed.records) ||
      !Array.isArray(parsed.users) ||
      !Array.isArray(parsed.vaultGoals) ||
      !Array.isArray(parsed.vaultRecords)
    ) {
      return null
    }
    return parsed
  } catch {
    return null
  }
}

export function saveDb(): void {
  if (!cache) return
  try {
    storage()?.setItem(STORAGE_KEY, JSON.stringify(cache))
  } catch {
    // 隐私模式 / 配额不足时退化为内存数据，接口仍可正常读写
  }
}

/** 获取单例库；跨月或缺省时用相对今天的演示数据重新播种 */
export function getDb(): MockDb {
  if (cache) return cache
  const stored = load()
  if (stored && stored.seedMonth === currentMonth()) {
    cache = stored
    return cache
  }
  cache = createSeedDb(new Date())
  saveDb()
  return cache
}

export function resetDb(): void {
  cache = createSeedDb(new Date())
  saveDb()
}

export function nextId(kind: keyof MockDb['seq']): number {
  const db = getDb()
  db.seq[kind] += 1
  return db.seq[kind]
}

export function findCategory(categoryId: number): StoredCategory | undefined {
  return getDb().categories.find((item) => item.id === categoryId)
}
