import { failure, success } from './http'
import type { MockRequest, MockResponse } from './http'
import { getDb } from './db'
import { isValidDateString, parseMonth } from './date'
import {
  getCategoryRanking,
  getDailyTrend,
  getHeatmap,
  getMonthlyComparison,
  getOverview,
} from './stats'

function monthParam(request: MockRequest): string | null {
  const month = request.query.get('month') ?? ''
  return parseMonth(month) ? month : null
}

export function overview(request: MockRequest): MockResponse {
  const month = monthParam(request)
  if (!month) return failure('month 格式需为 YYYY-MM')
  return success(getOverview(getDb(), request.userId, month))
}

export function categoryRanking(request: MockRequest): MockResponse {
  const startDate = request.query.get('startDate') ?? ''
  const endDate = request.query.get('endDate') ?? ''
  if (!isValidDateString(startDate) || !isValidDateString(endDate)) {
    return failure('startDate / endDate 格式需为 YYYY-MM-DD')
  }
  if (startDate > endDate) return failure('开始日期不能晚于结束日期')
  return success(getCategoryRanking(getDb(), request.userId, startDate, endDate))
}

export function heatmap(request: MockRequest): MockResponse {
  const month = monthParam(request)
  if (!month) return failure('month 格式需为 YYYY-MM')
  return success(getHeatmap(getDb(), request.userId, month))
}

export function dailyTrend(request: MockRequest): MockResponse {
  const month = monthParam(request)
  if (!month) return failure('month 格式需为 YYYY-MM')
  return success(getDailyTrend(getDb(), request.userId, month))
}

export function monthlyComparison(request: MockRequest): MockResponse {
  const raw = Number(request.query.get('months') ?? 6)
  const months = Number.isFinite(raw) ? Math.min(12, Math.max(3, Math.floor(raw))) : 6
  return success(getMonthlyComparison(getDb(), request.userId, months))
}
