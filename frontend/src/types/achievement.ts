/** 成就徽章（GET /user/achievements） */
export interface AchievementBadge {
  code: string
  name: string
  description: string
  /** 后端图标标识 */
  icon: string
  unlocked: boolean
  /** 当前进度 */
  progress: number
  /** 解锁目标 */
  target: number
  /** 进度单位：天 / 笔 / 元 */
  unit: string
}

export interface UserAchievements {
  activeDays: number
  streakDays: number
  /** YYYY-MM-DD HH:mm:ss，从未活跃时为 null */
  lastActiveAt: string | null
  totalRecords: number
  badges: AchievementBadge[]
}
