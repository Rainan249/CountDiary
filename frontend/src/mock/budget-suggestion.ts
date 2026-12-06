import { asBody, asString, failure, success } from './http'
import type { MockRequest, MockResponse } from './http'
import { getDb } from './db'
import { currentMonth, parseMonth, round2, shiftMonth } from './date'
import { monthBounds, recordsInRange } from './stats'

/**
 * Mock 版 AI 预算建议：按近 6 个月分类月均开销给出九折建议，
 * 保证无后端演示时也能完整走通 BudgetDialog。
 */
export function suggestBudget(request: MockRequest): MockResponse {
  const targetMonth = asString(asBody(request.body).targetMonth)
  if (!parseMonth(targetMonth)) return failure('targetMonth 格式需为 YYYY-MM')

  const db = getDb()
  const endMonth = targetMonth > currentMonth() ? currentMonth() : targetMonth
  const startMonth = shiftMonth(endMonth, -5)
  const start = monthBounds(startMonth)
  const end = monthBounds(endMonth)
  if (!start || !end) return failure('月份参数不合法')

  const records = recordsInRange(db, request.userId, start.start, end.end).filter(
    (record) => record.type === 1,
  )
  if (records.length === 0) {
    return failure('近 6 个月暂无支出记录，先记几笔账再让 AI 制定预算吧')
  }

  const totalByCategory = new Map<number, number>()
  const months = new Set<string>()
  for (const record of records) {
    totalByCategory.set(
      record.categoryId,
      round2((totalByCategory.get(record.categoryId) ?? 0) + record.amount),
    )
    months.add(record.recordDate.slice(0, 7))
  }
  const historyMonths = Math.max(1, months.size)
  const historyTotal = round2(records.reduce((sum, record) => sum + record.amount, 0))

  const categories = [...totalByCategory.entries()]
    .map(([categoryId, total]) => {
      const category = db.categories.find((item) => item.id === categoryId)
      const average = round2(total / historyMonths)
      const suggested = Math.max(1, round2(average * 0.9))
      return {
        categoryId,
        categoryName: category?.name ?? '未知分类',
        categoryIcon: category?.icon ?? 'MoreHorizontal',
        color: category?.color ?? '#868E96',
        averageMonthlyAmount: average,
        suggestedAmount: suggested,
        reason: `近 ${historyMonths} 个月月均 ${average.toFixed(2)} 元，建议按九折控制在 ${suggested.toFixed(2)} 元内。`,
        total,
      }
    })
    .sort((left, right) => right.suggestedAmount - left.suggestedAmount)

  const totalSuggested = round2(categories.reduce((sum, item) => sum + item.suggestedAmount, 0))
  return success({
    targetMonth,
    totalSuggested,
    historyMonths,
    summary: `近 ${historyMonths} 个月月均支出 ${historyTotal > 0 ? round2(historyTotal / historyMonths).toFixed(2) : '0.00'} 元，按分类九折收紧后建议合计 ${totalSuggested.toFixed(2)} 元。`,
    categories: categories.map(({ total: _total, ...item }) => item),
  })
}
