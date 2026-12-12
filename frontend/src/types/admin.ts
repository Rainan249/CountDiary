/** 0-普通用户，1-管理员 */
export type UserRole = 0 | 1

export type AdminBudgetStatus = 'NORMAL' | 'OVER' | 'UNSET'

export interface AdminCategoryShare {
  categoryName: string
  icon: string
  color: string
  /** 金额占比，保留 1 位小数 */
  percentage: number
  /** 全站该分类记账笔数 */
  recordCount: number
}

export interface AdminOverview {
  totalUsers: number
  todayActiveUsers: number
  totalRecords: number
  aiAdoptedUsers: number
  categoryShares: AdminCategoryShare[]
}

export interface AdminUser {
  id: number
  username: string
  nickname: string
  role: UserRole
  status: 0 | 1
  recordCount: number
  activeDays: number
  streakDays: number
  hasAiConfig: boolean
  hasVaultGoal: boolean
  budgetStatus: AdminBudgetStatus
  defaultPassword?: boolean
  /** YYYY-MM-DD HH:mm:ss */
  lastActiveAt: string | null
  /** YYYY-MM-DD HH:mm:ss */
  createdAt: string
}

export type AdminSortField = 'lastActiveAt' | 'activeDays' | 'streakDays'

export interface AdminUserQuery {
  page?: number
  size?: number
  keyword?: string
  status?: 0 | 1
  hasAi?: boolean
  sortBy?: AdminSortField
  sortOrder?: 'asc' | 'desc'
}

export interface AdminUserCreatePayload {
  username: string
  nickname: string
  role: UserRole
  /** 必填，6-20 位 */
  password: string
}

export interface AdminUserUpdatePayload {
  nickname: string
  role: UserRole
}

export interface AdminDefaultAiConfig {
  enabled: boolean
  baseUrl: string
  apiKey: string
  hasApiKey: boolean
  modelName: string
}

export interface AdminDefaultAiConfigSavePayload {
  enabled: boolean
  baseUrl: string
  apiKey: string
  modelName: string
}
