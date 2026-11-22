import type { RecordItem, RecordSource, RecordType, Result } from '@/types'
import { asBody, asNumber, asString, failure, pathId, success } from './http'
import type { MockRequest, MockResponse } from './http'
import { findCategory, getDb, nextId, saveDb } from './db'
import type { StoredRecord } from './db'
import { formatDateTime, isValidDateString, round2, todayStr } from './date'
import { createXlsxBlob } from './xlsx'

interface RecordFilters {
  startDate?: string
  endDate?: string
  type?: RecordType
  categoryId?: number
  keyword?: string
}

interface RecordPayload {
  categoryId: number
  type: RecordType
  amount: number
  recordDate: string
  remark: string
}

const SOURCE_TEXT: Record<RecordSource, string> = {
  0: '手动录入',
  1: '固定模板生成',
  2: 'AI助手记账',
}

function dateFilters(query: URLSearchParams): { filters?: RecordFilters; error?: Result<null> } {
  const startDate = query.get('startDate') ?? undefined
  const endDate = query.get('endDate') ?? undefined
  if (startDate && !isValidDateString(startDate)) return { error: failure('startDate 格式需为 YYYY-MM-DD') }
  if (endDate && !isValidDateString(endDate)) return { error: failure('endDate 格式需为 YYYY-MM-DD') }
  if (startDate && endDate && startDate > endDate) return { error: failure('开始日期不能晚于结束日期') }

  const typeRaw = query.get('type')
  const categoryRaw = query.get('categoryId')
  const type = typeRaw === '1' ? 1 : typeRaw === '2' ? 2 : undefined
  if (typeRaw && type === undefined) return { error: failure('收支类型不合法') }
  const categoryId = categoryRaw ? Number(categoryRaw) : undefined
  if (categoryId !== undefined && !Number.isFinite(categoryId)) return { error: failure('分类 ID 不合法') }

  const keyword = query.get('keyword')?.trim()
  return {
    filters: {
      startDate,
      endDate,
      type,
      categoryId,
      keyword: keyword || undefined,
    },
  }
}

function filterRecords(userId: number, filters: RecordFilters): StoredRecord[] {
  const keyword = filters.keyword?.toLowerCase()
  return getDb()
    .records.filter(
      (record) =>
        record.userId === userId &&
        (!filters.startDate || record.recordDate >= filters.startDate) &&
        (!filters.endDate || record.recordDate <= filters.endDate) &&
        (filters.type === undefined || record.type === filters.type) &&
        (filters.categoryId === undefined || record.categoryId === filters.categoryId) &&
        (!keyword || record.remark.toLowerCase().includes(keyword)),
    )
    .sort((a, b) => b.recordDate.localeCompare(a.recordDate) || b.id - a.id)
}

function toRecordItem(record: StoredRecord): RecordItem {
  const category = getDb().categories.find((item) => item.id === record.categoryId)
  return {
    id: record.id,
    categoryId: record.categoryId,
    categoryName: category?.name ?? '未知分类',
    categoryIcon: category?.icon ?? 'MoreHorizontal',
    categoryColor: category?.color ?? '#868E96',
    type: record.type,
    amount: record.amount,
    recordDate: record.recordDate,
    remark: record.remark,
    source: record.source,
    createdAt: record.createdAt,
  }
}

function readPayload(body: Record<string, unknown>): { payload?: RecordPayload; error?: Result<null> } {
  const categoryId = asNumber(body.categoryId)
  const typeRaw = asNumber(body.type)
  const amount = asNumber(body.amount)
  const recordDate = asString(body.recordDate)
  const remark = asString(body.remark).trim()

  if (categoryId === null) return { error: failure('请选择分类') }
  const category = findCategory(categoryId)
  if (!category) return { error: failure('分类不存在') }
  if (typeRaw !== 1 && typeRaw !== 2) return { error: failure('收支类型不合法') }
  if (typeRaw !== category.type) return { error: failure('收支类型与分类不一致') }
  if (amount === null || amount <= 0) return { error: failure('金额必须大于 0') }
  if (amount > 99999999.99) return { error: failure('金额超出允许范围') }
  if (Math.abs(amount * 100 - Math.round(amount * 100)) > 1e-6) {
    return { error: failure('金额最多保留 2 位小数') }
  }
  if (!isValidDateString(recordDate)) return { error: failure('recordDate 格式需为 YYYY-MM-DD') }
  if (remark.length > 200) return { error: failure('备注最多 200 个字符') }

  return { payload: { categoryId, type: typeRaw, amount: round2(amount), recordDate, remark } }
}

export function listRecords(request: MockRequest): MockResponse {
  const { filters, error } = dateFilters(request.query)
  if (error || !filters) return error ?? failure('查询参数不合法')

  const pageRaw = Number(request.query.get('page') ?? 1)
  const sizeRaw = Number(request.query.get('size') ?? 10)
  const page = Number.isFinite(pageRaw) && pageRaw > 0 ? Math.floor(pageRaw) : 1
  const size = Number.isFinite(sizeRaw) && sizeRaw > 0 ? Math.min(100, Math.floor(sizeRaw)) : 10

  const matched = filterRecords(request.userId, filters)
  const start = (page - 1) * size
  return success({
    total: matched.length,
    page,
    size,
    list: matched.slice(start, start + size).map(toRecordItem),
  })
}

export function createRecord(request: MockRequest): MockResponse {
  const { payload, error } = readPayload(asBody(request.body))
  if (error || !payload) return error ?? failure('参数不合法')

  const id = nextId('record')
  getDb().records.push({
    id,
    userId: request.userId,
    categoryId: payload.categoryId,
    type: payload.type,
    amount: payload.amount,
    recordDate: payload.recordDate,
    remark: payload.remark,
    source: 0,
    createdAt: formatDateTime(new Date()),
  })
  saveDb()
  return success({ id })
}

export function updateRecord(request: MockRequest): MockResponse {
  const id = pathId(request.path)
  if (id === null) return failure('账单 ID 不合法')
  const record = getDb().records.find((item) => item.id === id)
  if (!record) return failure('账单不存在')
  if (record.userId !== request.userId) return failure('无权操作他人的账单', 403)

  const { payload, error } = readPayload(asBody(request.body))
  if (error || !payload) return error ?? failure('参数不合法')

  record.categoryId = payload.categoryId
  record.type = payload.type
  record.amount = payload.amount
  record.recordDate = payload.recordDate
  record.remark = payload.remark
  saveDb()
  return success(null)
}

export function deleteRecord(request: MockRequest): MockResponse {
  const id = pathId(request.path)
  if (id === null) return failure('账单 ID 不合法')
  const db = getDb()
  const record = db.records.find((item) => item.id === id)
  if (!record) return failure('账单不存在')
  if (record.userId !== request.userId) return failure('无权操作他人的账单', 403)

  db.records = db.records.filter((item) => item.id !== id)
  saveDb()
  return success(null)
}

export function exportRecords(request: MockRequest): MockResponse {
  const { filters, error } = dateFilters(request.query)
  if (error || !filters) return error ?? failure('查询参数不合法')

  const rows = filterRecords(request.userId, filters).map((record) => {
    const categoryName = getDb().categories.find((item) => item.id === record.categoryId)?.name ?? '未知分类'
    return [
      record.recordDate,
      record.type === 1 ? '支出' : '收入',
      categoryName,
      record.amount,
      SOURCE_TEXT[record.source],
      record.remark,
    ]
  })
  const blob = createXlsxBlob(['日期', '收支类型', '分类', '金额', '来源', '备注'], rows)
  return {
    type: 'blob',
    blob,
    filename: `ledger_export_${todayStr().replace(/-/g, '')}.xlsx`,
  }
}
