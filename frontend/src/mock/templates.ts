import type { RecurringTemplate, Result } from '@/types'
import { asBody, asNumber, asString, failure, pathId, success } from './http'
import type { MockRequest, MockResponse } from './http'
import { findCategory, getDb, nextId, saveDb } from './db'
import type { StoredTemplate } from './db'
import { formatDateTime, isValidDateString, round2, todayStr } from './date'

interface TemplatePayload {
  categoryId: number
  title: string
  amount: number
  billingDay: number
  autoGenerate: 0 | 1
  remark: string
}

function readPayload(body: Record<string, unknown>): { payload?: TemplatePayload; error?: Result<null> } {
  const categoryId = asNumber(body.categoryId)
  const title = asString(body.title).trim()
  const amount = asNumber(body.amount)
  const billingDay = asNumber(body.billingDay)
  const autoGenerateRaw = asNumber(body.autoGenerate)
  const remark = asString(body.remark).trim()

  if (categoryId === null) return { error: failure('请选择支出分类') }
  const category = findCategory(categoryId)
  if (!category) return { error: failure('分类不存在') }
  if (category.type !== 1) return { error: failure('固定支出模板仅支持支出类分类') }
  if (title.length < 1 || title.length > 50) return { error: failure('名称长度需为 1-50 个字符') }
  if (amount === null || amount <= 0) return { error: failure('金额必须大于 0') }
  if (Math.abs(amount * 100 - Math.round(amount * 100)) > 1e-6) {
    return { error: failure('金额最多保留 2 位小数') }
  }
  if (billingDay === null || !Number.isInteger(billingDay) || billingDay < 1 || billingDay > 31) {
    return { error: failure('扣款日需为 1-31 的整数') }
  }
  if (autoGenerateRaw !== 0 && autoGenerateRaw !== 1) return { error: failure('autoGenerate 只能为 0 或 1') }
  if (remark.length > 200) return { error: failure('备注最多 200 个字符') }

  return {
    payload: {
      categoryId,
      title,
      amount: round2(amount),
      billingDay,
      autoGenerate: autoGenerateRaw,
      remark,
    },
  }
}

function toTemplate(template: StoredTemplate): RecurringTemplate {
  const category = getDb().categories.find((item) => item.id === template.categoryId)
  return {
    id: template.id,
    categoryId: template.categoryId,
    categoryName: category?.name ?? '未知分类',
    categoryColor: category?.color ?? '#868E96',
    title: template.title,
    amount: template.amount,
    billingDay: template.billingDay,
    autoGenerate: template.autoGenerate,
    lastGeneratedMonth: template.lastGeneratedMonth,
    remark: template.remark,
  }
}

export function listTemplates(request: MockRequest): MockResponse {
  const list = getDb()
    .templates.filter((item) => item.userId === request.userId)
    .sort((a, b) => a.id - b.id)
    .map(toTemplate)
  return success(list)
}

export function createTemplate(request: MockRequest): MockResponse {
  const { payload, error } = readPayload(asBody(request.body))
  if (error || !payload) return error ?? failure('参数不合法')

  const id = nextId('template')
  getDb().templates.push({ id, userId: request.userId, lastGeneratedMonth: null, ...payload })
  saveDb()
  return success({ id })
}

export function updateTemplate(request: MockRequest): MockResponse {
  const id = pathId(request.path)
  if (id === null) return failure('模板 ID 不合法')
  const template = getDb().templates.find((item) => item.id === id)
  if (!template) return failure('模板不存在')
  if (template.userId !== request.userId) return failure('无权操作他人的模板', 403)

  const { payload, error } = readPayload(asBody(request.body))
  if (error || !payload) return error ?? failure('参数不合法')

  template.categoryId = payload.categoryId
  template.title = payload.title
  template.amount = payload.amount
  template.billingDay = payload.billingDay
  template.autoGenerate = payload.autoGenerate
  template.remark = payload.remark
  saveDb()
  return success(null)
}

export function deleteTemplate(request: MockRequest): MockResponse {
  const id = pathId(request.path)
  if (id === null) return failure('模板 ID 不合法')
  const db = getDb()
  const template = db.templates.find((item) => item.id === id)
  if (!template) return failure('模板不存在')
  if (template.userId !== request.userId) return failure('无权操作他人的模板', 403)

  db.templates = db.templates.filter((item) => item.id !== id)
  saveDb()
  return success(null)
}

export function triggerTemplate(request: MockRequest): MockResponse {
  const id = pathId(request.path)
  if (id === null) return failure('模板 ID 不合法')
  const db = getDb()
  const template = db.templates.find((item) => item.id === id)
  if (!template) return failure('模板不存在')
  if (template.userId !== request.userId) return failure('无权操作他人的模板', 403)

  const body = asBody(request.body)
  const dateInput = asString(body.recordDate)
  if (dateInput && !isValidDateString(dateInput)) return failure('recordDate 格式需为 YYYY-MM-DD')
  const recordDate = dateInput || todayStr()

  const recordId = nextId('record')
  const remark = `[固定支出] ${template.title}${template.remark ? ` ${template.remark}` : ''}`
  db.records.push({
    id: recordId,
    userId: request.userId,
    categoryId: template.categoryId,
    type: 1,
    amount: template.amount,
    recordDate,
    remark,
    source: 1,
    createdAt: formatDateTime(new Date()),
  })
  const triggerMonth = recordDate.slice(0, 7)
  if (!template.lastGeneratedMonth || triggerMonth > template.lastGeneratedMonth) {
    template.lastGeneratedMonth = triggerMonth
  }
  saveDb()
  return success({ recordId })
}
