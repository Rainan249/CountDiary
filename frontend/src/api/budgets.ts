import type { BudgetOverview, BudgetPayload } from '@/types'
import { request } from './request'

export function getBudget(month: string): Promise<BudgetOverview> {
  return request<BudgetOverview>({ url: '/budgets', method: 'get', params: { month } })
}

export function setBudget(payload: BudgetPayload): Promise<null> {
  return request<null>({ url: '/budgets', method: 'post', data: payload })
}

export const budgetApi = { get: getBudget, set: setBudget }
