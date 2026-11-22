/** 月度收支核心概览 */
export interface MonthlyOverview {
  /** YYYY-MM */
  month: string
  totalExpense: number
  totalIncome: number
  /** totalIncome - totalExpense */
  balance: number
  expenseCount: number
  incomeCount: number
}

/** 分类累计消耗排行项（仅支出） */
export interface CategoryRankingItem {
  categoryId: number
  categoryName: string
  categoryIcon: string
  color: string
  totalAmount: number
  count: number
  /** 占区间总支出百分比（%） */
  expenseRatio: number
  /** 占当月总预算百分比（%），无预算或区间跨月时为 null */
  budgetRatio: number | null
}

export interface DailyAmount {
  /** YYYY-MM-DD */
  date: string
  amount: number
}

/** 月度消费热力图与零消费统计 */
export interface HeatmapData {
  /** YYYY-MM */
  month: string
  zeroExpenseDays: number
  dailyList: DailyAmount[]
}

/** 近 N 个月收支对比项 */
export interface MonthlyComparisonItem {
  /** YYYY-MM */
  month: string
  expense: number
  income: number
}

/** 分类排行查询参数 */
export interface CategoryRankingQuery {
  startDate: string
  endDate: string
}

/** 月份查询参数 */
export interface MonthQuery {
  /** YYYY-MM */
  month: string
}

/** 近 N 个月对比查询参数 */
export interface MonthlyComparisonQuery {
  /** 默认 6，范围 3-12 */
  months?: number
}
