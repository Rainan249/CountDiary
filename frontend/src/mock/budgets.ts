import { asBody, asNumber, asString, failure, success } from './http'
import type { MockRequest, MockResponse } from './http'
import { getDb, nextId, saveDb } from './db'
import { parseMonth, round2 } from './date'
import { getBudgetOverview } from './stats'

export function getBudget(request: MockRequest): MockResponse {
  const month = request.query.get('month') ?? ''
  if (!parseMonth(month)) return failure('month 格式需为 YYYY-MM')
  return success(getBudgetOverview(getDb(), request.userId, month))
}

export function setBudget(request: MockRequest): MockResponse {
  const body = asBody(request.body)
  const targetMonth = asString(body.targetMonth)
  const amount = asNumber(body.amount)
  if (!parseMonth(targetMonth)) return failure('targetMonth 格式需为 YYYY-MM')
  if (amount === null || amount <= 0) return failure('预算金额必须大于 0')
  if (amount > 99999999.99) return failure('预算金额超出允许范围')

  const db = getDb()
  const existing = db.budgets.find(
    (item) => item.userId === request.userId && item.targetMonth === targetMonth,
  )
  if (existing) {
    existing.amount = round2(amount)
  } else {
    db.budgets.push({
      id: nextId('budget'),
      userId: request.userId,
      targetMonth,
      amount: round2(amount),
    })
  }
  saveDb()
  return success(null)
}
