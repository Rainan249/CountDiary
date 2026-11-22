export type BudgetAlertLevel = 'NONE' | 'NORMAL' | 'WARNING' | 'EXCEEDED'

/** 指定月份的预算与预警状态（未设置预算时 hasBudget=false，其余金额字段为 0.00） */
export interface BudgetOverview {
  hasBudget: boolean
  /** YYYY-MM */
  targetMonth: string
  budgetAmount: number
  usedAmount: number
  /** budgetAmount - usedAmount，超支为负数 */
  remainingAmount: number
  /** 当月剩余日均可用额度，历史月为 0.00 */
  dailyAvailable: number
  /** 预算使用率（%），两位小数 */
  usageRate: number
  alertLevel: BudgetAlertLevel
}

/** GET /budgets 查询参数 */
export interface BudgetQuery {
  /** YYYY-MM */
  month: string
}

/** 设置 / 更新月度预算 */
export interface BudgetPayload {
  /** YYYY-MM */
  targetMonth: string
  amount: number
}
