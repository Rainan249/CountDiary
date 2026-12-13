import type { AxiosAdapter, AxiosResponse, InternalAxiosRequestConfig } from 'axios'
import type { Result } from '@/types'
import { getToken, setToken } from '@/utils/token'
import { DEMO_USER_ID } from './constants'
import { getDb } from './db'
import { asBody, isMockBlob } from './http'
import type { MockHandler, MockMethod, MockRequest, MockResponse } from './http'
import { createMockToken, parseMockToken } from './token'
import * as account from './account'
import * as analytics from './analytics'
import * as budgets from './budgets'
import * as categories from './categories'
import * as records from './records'
import * as templates from './templates'
import * as vault from './vault'
import { diagnose, latestDiagnosis, streamChat } from './ai'
import { suggestBudget } from './budget-suggestion'
import {
  deleteAiConfig,
  fetchAdminDefaultModels,
  fetchModels,
  getAdminDefaultAiConfig,
  getAiConfig,
  saveAdminDefaultAiConfig,
  saveAiConfig,
  useDefaultAiConfig,
} from './ai-config'

interface MockRoute {
  method: MockMethod
  pattern: RegExp
  handler: MockHandler
  isPublic?: boolean
}

const routes: MockRoute[] = [
  { method: 'POST', pattern: /^\/auth\/register$/, handler: account.register, isPublic: true },
  { method: 'POST', pattern: /^\/auth\/login$/, handler: account.login, isPublic: true },
  { method: 'POST', pattern: /^\/auth\/logout$/, handler: account.logout },
  { method: 'GET', pattern: /^\/user\/me$/, handler: account.me },
  { method: 'GET', pattern: /^\/user\/achievements$/, handler: account.achievements },
  { method: 'PUT', pattern: /^\/user\/profile$/, handler: account.updateProfile },
  { method: 'PUT', pattern: /^\/user\/password$/, handler: account.changePassword },
  { method: 'GET', pattern: /^\/categories$/, handler: categories.listCategories },
  { method: 'POST', pattern: /^\/categories$/, handler: categories.createCategory },
  { method: 'PUT', pattern: /^\/categories\/\d+$/, handler: categories.updateCategory },
  { method: 'DELETE', pattern: /^\/categories\/\d+$/, handler: categories.deleteCategory },
  { method: 'GET', pattern: /^\/records$/, handler: records.listRecords },
  { method: 'POST', pattern: /^\/records$/, handler: records.createRecord },
  { method: 'GET', pattern: /^\/records\/export$/, handler: records.exportRecords },
  { method: 'GET', pattern: /^\/records\/import-template$/, handler: records.downloadImportTemplate },
  { method: 'POST', pattern: /^\/records\/import$/, handler: records.importRecords },
  { method: 'GET', pattern: /^\/records\/trash$/, handler: records.listTrash },
  { method: 'DELETE', pattern: /^\/records\/trash$/, handler: records.clearTrash },
  { method: 'POST', pattern: /^\/records\/receipt$/, handler: records.uploadReceipt },
  { method: 'GET', pattern: /^\/records\/receipts\/.+$/, handler: records.previewReceipt },
  { method: 'POST', pattern: /^\/records\/\d+\/restore$/, handler: records.restoreRecord },
  { method: 'DELETE', pattern: /^\/records\/\d+\/permanent$/, handler: records.permanentDeleteRecord },
  { method: 'PUT', pattern: /^\/records\/\d+$/, handler: records.updateRecord },
  { method: 'DELETE', pattern: /^\/records\/\d+$/, handler: records.deleteRecord },
  { method: 'GET', pattern: /^\/budgets$/, handler: budgets.getBudget },
  { method: 'POST', pattern: /^\/budgets$/, handler: budgets.setBudget },
  { method: 'GET', pattern: /^\/vault\/summary$/, handler: vault.getSummary },
  { method: 'GET', pattern: /^\/vault\/goals$/, handler: vault.getGoals },
  { method: 'POST', pattern: /^\/vault\/goals$/, handler: vault.createGoal },
  { method: 'PUT', pattern: /^\/vault\/goals\/\d+$/, handler: vault.updateGoal },
  { method: 'DELETE', pattern: /^\/vault\/goals\/\d+$/, handler: vault.deleteGoal },
  { method: 'POST', pattern: /^\/vault\/records$/, handler: vault.createRecord },
  { method: 'DELETE', pattern: /^\/vault\/records\/\d+$/, handler: vault.deleteRecord },
  { method: 'POST', pattern: /^\/vault\/transfer-surplus$/, handler: vault.transferSurplus },
  { method: 'GET', pattern: /^\/templates$/, handler: templates.listTemplates },
  { method: 'POST', pattern: /^\/templates$/, handler: templates.createTemplate },
  { method: 'PUT', pattern: /^\/templates\/\d+$/, handler: templates.updateTemplate },
  { method: 'DELETE', pattern: /^\/templates\/\d+$/, handler: templates.deleteTemplate },
  { method: 'POST', pattern: /^\/templates\/\d+\/trigger$/, handler: templates.triggerTemplate },
  { method: 'GET', pattern: /^\/analytics\/overview$/, handler: analytics.overview },
  { method: 'GET', pattern: /^\/analytics\/category-ranking$/, handler: analytics.categoryRanking },
  { method: 'GET', pattern: /^\/analytics\/heatmap$/, handler: analytics.heatmap },
  { method: 'GET', pattern: /^\/analytics\/daily-trend$/, handler: analytics.dailyTrend },
  { method: 'GET', pattern: /^\/analytics\/monthly-comparison$/, handler: analytics.monthlyComparison },
  { method: 'POST', pattern: /^\/ai\/diagnosis$/, handler: diagnose },
  { method: 'GET', pattern: /^\/ai\/diagnosis\/latest$/, handler: latestDiagnosis },
  { method: 'POST', pattern: /^\/ai\/budget-suggestion$/, handler: suggestBudget },
  { method: 'GET', pattern: /^\/ai\/config$/, handler: getAiConfig },
  { method: 'PUT', pattern: /^\/ai\/config$/, handler: saveAiConfig },
  { method: 'POST', pattern: /^\/ai\/config\/use-default$/, handler: useDefaultAiConfig },
  { method: 'DELETE', pattern: /^\/ai\/config$/, handler: deleteAiConfig },
  { method: 'POST', pattern: /^\/ai\/models$/, handler: fetchModels },
  { method: 'GET', pattern: /^\/admin\/overview$/, handler: account.adminOverview },
  { method: 'GET', pattern: /^\/admin\/users$/, handler: account.adminListUsers },
  { method: 'POST', pattern: /^\/admin\/users$/, handler: account.adminCreateUser },
  { method: 'PUT', pattern: /^\/admin\/users\/\d+$/, handler: account.adminUpdateUser },
  { method: 'DELETE', pattern: /^\/admin\/users\/\d+$/, handler: account.adminDeleteUser },
  { method: 'PATCH', pattern: /^\/admin\/users\/\d+\/status$/, handler: account.adminUpdateStatus },
  { method: 'POST', pattern: /^\/admin\/users\/\d+\/reset-password$/, handler: account.adminResetPassword },
  { method: 'GET', pattern: /^\/admin\/ai-default$/, handler: getAdminDefaultAiConfig },
  { method: 'PUT', pattern: /^\/admin\/ai-default$/, handler: saveAdminDefaultAiConfig },
  { method: 'POST', pattern: /^\/admin\/ai-default\/models$/, handler: fetchAdminDefaultModels },
  { method: 'GET', pattern: /^\/admin\/categories$/, handler: categories.adminListCategories },
  { method: 'POST', pattern: /^\/admin\/categories$/, handler: categories.adminCreateCategory },
  { method: 'PUT', pattern: /^\/admin\/categories\/\d+$/, handler: categories.adminUpdateCategory },
  { method: 'DELETE', pattern: /^\/admin\/categories\/\d+$/, handler: categories.adminDeleteCategory },
]

/** 从 axios 配置还原 mock 请求；baseURL + url 已经过 axios 合并 */
function toMockRequest(config: InternalAxiosRequestConfig): MockRequest {
  const url = new URL(`${config.baseURL ?? ''}${config.url ?? ''}`, 'http://mock.local')
  const query = url.searchParams
  if (config.params && typeof config.params === 'object') {
    for (const [key, value] of Object.entries(config.params as Record<string, unknown>)) {
      if (value === undefined || value === null || value === '') continue
      query.set(key, String(value))
    }
  }

  let data: unknown = config.data
  if (typeof data === 'string') {
    try {
      data = JSON.parse(data)
    } catch {
      // 非 JSON 请求体（如文件上传）不做处理
    }
  }

  return {
    method: (config.method ?? 'get').toUpperCase() as MockMethod,
    path: url.pathname.replace(/^\/api\/v1/, '') || '/',
    query,
    body: asBody(data),
    rawBody: config.data,
    userId: 0,
  }
}

function unauthorized(): Result<null> {
  return { code: 401, message: '登录状态已失效，请重新登录', data: null }
}

function toAxiosResponse<T>(
  config: InternalAxiosRequestConfig,
  data: T,
  headers: Record<string, string> = {},
): AxiosResponse<T> {
  return { data, status: 200, statusText: 'OK', headers, config, request: { mock: true } }
}

function delay(ms: number): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, ms))
}

/** axios 自定义 adapter：所有请求在浏览器内完成，无需后端 */
export const mockAdapter: AxiosAdapter = async (config) => {
  await delay(70 + Math.floor(Math.random() * 160))

  const request = toMockRequest(config)
  const route = routes.find((item) => item.method === request.method && item.pattern.test(request.path))
  if (!route) {
    return toAxiosResponse<Result<null>>(config, {
      code: 404,
      message: `Mock 未实现该接口：${request.method} ${request.path}`,
      data: null,
    })
  }

  let userId = 0
  if (!route.isPublic) {
    const authorization = config.headers?.Authorization
    const token = typeof authorization === 'string' ? authorization.replace(/^Bearer\s+/i, '') : null
    const parsed = parseMockToken(token)
    const currentUser = parsed === null ? undefined : getDb().users.find((user) => user.id === parsed)
    if (!currentUser) {
      return toAxiosResponse(config, unauthorized())
    }
    if (currentUser.status === 0) {
      return toAxiosResponse(config, {
        code: 403,
        message: '该账号已被管理员禁用',
        data: null,
      })
    }
    userId = currentUser.id
  }

  const result: MockResponse = await route.handler({ ...request, userId })
  if (isMockBlob(result)) {
    return toAxiosResponse(config, result.blob, {
      'content-disposition': `attachment; filename="${result.filename}"`,
    })
  }
  return toAxiosResponse(config, result)
}

/**
 * Mock 模式下自动登录演示账号，保证首次打开页面即可读写数据；
 * 已存在有效 token（例如刚注册的账号）时不会覆盖。
 */
export function ensureDemoSession(): void {
  const existing = parseMockToken(getToken())
  if (existing !== null && getDb().users.some((user) => user.id === existing)) return
  const demo = getDb().users.find((user) => user.id === DEMO_USER_ID)
  if (demo) setToken(createMockToken(demo.id))
}

export { streamChat }
