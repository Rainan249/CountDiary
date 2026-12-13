import { eachDayOfMonth, monthOf, parseMonth, percent, round2 } from './date'
import type { MockDb, StoredRecord } from './db'
import type {
  BudgetOverview,
  CategoryRankingItem,
  DailyAmount,
  HeatmapData,
  MonthlyComparisonItem,
  MonthlyOverview,
} from '@/types'

export interface MonthBounds {
  start: string
  end: string
  totalDays: number
}

export function monthBounds(month: string): MonthBounds | null {
  const parsed = parseMonth(month)
  if (!parsed) return null
  return {
    start: `${month}-01`,
    end: `${month}-${String(parsed.totalDays).padStart(2, '0')}`,
    totalDays: parsed.totalDays,
  }
}

export function recordsInRange(
  db: MockDb,
  userId: number,
  startDate: string,
  endDate: string,
): StoredRecord[] {
  return db.records.filter(
    (record) =>
      record.userId === userId &&
      record.deleted !== 1 &&
      record.recordDate >= startDate &&
      record.recordDate <= endDate,
  )
}

export function sumAmount(records: StoredRecord[], type: 1 | 2): number {
  return round2(records.filter((record) => record.type === type).reduce((sum, record) => sum + record.amount, 0))
}

export function getOverview(db: MockDb, userId: number, month: string): MonthlyOverview {
  const bounds = monthBounds(month)
  const records = bounds
    ? recordsInRange(db, userId, bounds.start, bounds.end).filter((record) => record.type === 1)
    : []
  const totalExpense = round2(records.reduce((sum, record) => sum + record.amount, 0))
  const budget = db.budgets.find((item) => item.userId === userId && item.targetMonth === month)
  return {
    month,
    hasBudget: budget !== undefined,
    budgetAmount: budget?.amount ?? 0,
    totalExpense,
    remainingBudget: budget ? round2(budget.amount - totalExpense) : 0,
    expenseCount: records.length,
    zeroExpenseDays: getHeatmap(db, userId, month).zeroExpenseDays,
  }
}

export function getBudgetOverview(db: MockDb, userId: number, month: string): BudgetOverview {
  const bounds = monthBounds(month)
  const usedAmount = bounds ? sumAmount(recordsInRange(db, userId, bounds.start, bounds.end), 1) : 0
  const budget = db.budgets.find((item) => item.userId === userId && item.targetMonth === month)
  if (!budget) {
    return {
      hasBudget: false,
      targetMonth: month,
      budgetAmount: 0,
      usedAmount,
      remainingAmount: 0,
      dailyAvailable: 0,
      usageRate: 0,
      alertLevel: 'NONE',
    }
  }

  const now = new Date()
  const current = monthOf(now)
  const remainingAmount = round2(budget.amount - usedAmount)
  const usageRate = round2((usedAmount / budget.amount) * 100)
  let dailyAvailable = 0
  if (month === current && bounds) {
    const remainingDays = bounds.totalDays - now.getDate() + 1
    dailyAvailable = remainingDays > 0 ? round2(Math.max(0, remainingAmount) / remainingDays) : 0
  } else if (month > current && bounds) {
    dailyAvailable = round2(budget.amount / bounds.totalDays)
  }

  let alertLevel: BudgetOverview['alertLevel'] = 'NORMAL'
  if (usageRate > 100) alertLevel = 'EXCEEDED'
  else if (usageRate >= 80) alertLevel = 'WARNING'

  return {
    hasBudget: true,
    targetMonth: month,
    budgetAmount: budget.amount,
    usedAmount,
    remainingAmount,
    dailyAvailable,
    usageRate,
    alertLevel,
  }
}

export function getCategoryRanking(
  db: MockDb,
  userId: number,
  startDate: string,
  endDate: string,
): CategoryRankingItem[] {
  const expenses = recordsInRange(db, userId, startDate, endDate).filter((record) => record.type === 1)
  const total = round2(expenses.reduce((sum, record) => sum + record.amount, 0))
  const singleMonth = startDate.slice(0, 7) === endDate.slice(0, 7) ? startDate.slice(0, 7) : null
  const budget = singleMonth
    ? db.budgets.find((item) => item.userId === userId && item.targetMonth === singleMonth)
    : undefined

  const grouped = new Map<number, { totalAmount: number; count: number }>()
  for (const record of expenses) {
    const current = grouped.get(record.categoryId) ?? { totalAmount: 0, count: 0 }
    current.totalAmount = round2(current.totalAmount + record.amount)
    current.count += 1
    grouped.set(record.categoryId, current)
  }

  return [...grouped.entries()]
    .map(([categoryId, value]) => {
      const category = db.categories.find((item) => item.id === categoryId)
      return {
        categoryId,
        categoryName: category?.name ?? '未知分类',
        categoryIcon: category?.icon ?? 'MoreHorizontal',
        color: category?.color ?? '#868E96',
        totalAmount: value.totalAmount,
        count: value.count,
        expenseRatio: percent(value.totalAmount, total),
        budgetRatio: budget ? percent(value.totalAmount, budget.amount) : null,
      }
    })
    .sort((a, b) => b.totalAmount - a.totalAmount)
}

export function getDailyTrend(db: MockDb, userId: number, month: string): DailyAmount[] {
  const bounds = monthBounds(month)
  if (!bounds) return []
  const daily = new Map<string, number>()
  for (const record of recordsInRange(db, userId, bounds.start, bounds.end)) {
    if (record.type !== 1) continue
    daily.set(record.recordDate, round2((daily.get(record.recordDate) ?? 0) + record.amount))
  }
  return eachDayOfMonth(month).map((date) => ({ date, amount: daily.get(date) ?? 0 }))
}

export function getHeatmap(db: MockDb, userId: number, month: string): HeatmapData {
  const bounds = monthBounds(month)
  const dailyList = getDailyTrend(db, userId, month)
  if (!bounds) return { month, zeroExpenseDays: 0, dailyList: [] }

  const current = monthOf(new Date())
  let countedDays = 0
  if (month === current) {
    countedDays = Math.min(bounds.totalDays, new Date().getDate())
  } else if (month < current) {
    countedDays = bounds.totalDays
  }
  const zeroExpenseDays = dailyList.slice(0, countedDays).filter((item) => item.amount === 0).length
  return { month, zeroExpenseDays, dailyList }
}

export function getMonthlyComparison(db: MockDb, userId: number, months: number): MonthlyComparisonItem[] {
  const now = new Date()
  const list: MonthlyComparisonItem[] = []
  for (let offset = months - 1; offset >= 0; offset -= 1) {
    const date = new Date(now.getFullYear(), now.getMonth() - offset, 1)
    const month = monthOf(date)
    const overview = getOverview(db, userId, month)
    const budget = db.budgets.find((item) => item.userId === userId && item.targetMonth === month)
    list.push({ month, budget: budget?.amount ?? 0, expense: overview.totalExpense })
  }
  return list
}

/** 某月单笔最高支出（AI 诊断用） */
export function getLargestExpense(
  db: MockDb,
  userId: number,
  month: string,
): { record: StoredRecord; categoryName: string } | null {
  const bounds = monthBounds(month)
  if (!bounds) return null
  const expenses = recordsInRange(db, userId, bounds.start, bounds.end).filter((record) => record.type === 1)
  if (expenses.length === 0) return null
  const record = expenses.reduce((max, item) => (item.amount > max.amount ? item : max), expenses[0]!)
  const categoryName = db.categories.find((item) => item.id === record.categoryId)?.name ?? '未知分类'
  return { record, categoryName }
}
