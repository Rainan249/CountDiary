import type {
  CategoryRankingItem,
  CategoryRankingQuery,
  DailyAmount,
  HeatmapData,
  MonthlyComparisonItem,
  MonthlyInsights,
  MonthlyOverview,
} from '@/types'
import { request } from './request'

export function getOverview(month: string): Promise<MonthlyOverview> {
  return request<MonthlyOverview>({ url: '/analytics/overview', method: 'get', params: { month } })
}

export function getCategoryRanking(params: CategoryRankingQuery): Promise<CategoryRankingItem[]> {
  return request<CategoryRankingItem[]>({ url: '/analytics/category-ranking', method: 'get', params })
}

export function getHeatmap(month: string): Promise<HeatmapData> {
  return request<HeatmapData>({ url: '/analytics/heatmap', method: 'get', params: { month } })
}

export function getDailyTrend(month: string): Promise<DailyAmount[]> {
  return request<DailyAmount[]>({ url: '/analytics/daily-trend', method: 'get', params: { month } })
}

export function getMonthlyComparison(months = 6): Promise<MonthlyComparisonItem[]> {
  return request<MonthlyComparisonItem[]>({ url: '/analytics/monthly-comparison', method: 'get', params: { months } })
}

export function getMonthlyInsights(month: string): Promise<MonthlyInsights> {
  return request<MonthlyInsights>({ url: '/analytics/insights', method: 'get', params: { month } })
}

export const analyticsApi = {
  overview: getOverview,
  categoryRanking: getCategoryRanking,
  heatmap: getHeatmap,
  dailyTrend: getDailyTrend,
  monthlyComparison: getMonthlyComparison,
  insights: getMonthlyInsights,
}
