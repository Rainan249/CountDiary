import type { RecordItem, RecordSource, Result } from '@/types'
import { asBody, asNumber, asString, failure, pathId, success } from './http'
import type { MockRequest, MockResponse } from './http'
import { findCategory, getDb, nextId, saveDb } from './db'
import type { StoredRecord } from './db'
import { formatDateTime, isValidDateString, round2, todayStr } from './date'
import { createXlsxBlob } from './xlsx'
import { touchUserActivity } from './account'

interface RecordFilters {
  startDate?: string
  endDate?: string
  categoryId?: number
  keyword?: string
}

interface RecordPayload {
  categoryId: number
  amount: number
  recordDate: string
  remark: string
  moodTag?: string | null
  receiptPath?: string | null
}

const mockReceipts = new Map<string, Blob>()
const SAFE_RECEIPT_PATTERN = /^u([1-9][0-9]*)_[0-9a-f]{32}\.(jpg|jpeg|png|webp)$/

const SOURCE_TEXT: Record<RecordSource, string> = {
  0: '手动录入',
  1: '固定模板生成',
  2: 'AI助手记账',
  3: 'Excel导入',
}

function dateFilters(query: URLSearchParams): { filters?: RecordFilters; error?: Result<null> } {
  const startDate = query.get('startDate') ?? undefined
  const endDate = query.get('endDate') ?? undefined
  if (startDate && !isValidDateString(startDate)) return { error: failure('startDate 格式需为 YYYY-MM-DD') }
  if (endDate && !isValidDateString(endDate)) return { error: failure('endDate 格式需为 YYYY-MM-DD') }
  if (startDate && endDate && startDate > endDate) return { error: failure('开始日期不能晚于结束日期') }

  const categoryRaw = query.get('categoryId')
  const categoryId = categoryRaw ? Number(categoryRaw) : undefined
  if (categoryId !== undefined && !Number.isFinite(categoryId)) return { error: failure('分类 ID 不合法') }

  const keyword = query.get('keyword')?.trim()
  return {
    filters: {
      startDate,
      endDate,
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
        record.type === 1 &&
        record.deleted !== 1 &&
        (!filters.startDate || record.recordDate >= filters.startDate) &&
        (!filters.endDate || record.recordDate <= filters.endDate) &&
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
    moodTag: record.moodTag ?? null,
    receiptPath: record.receiptPath ?? null,
    source: record.source,
    createdAt: record.createdAt,
    deletedAt: record.deletedAt ?? null,
  }
}

function readPayload(
  userId: number,
  body: Record<string, unknown>,
): { payload?: RecordPayload; error?: Result<null> } {
  const categoryId = asNumber(body.categoryId)
  const amount = asNumber(body.amount)
  const recordDate = asString(body.recordDate)
  const remark = asString(body.remark).trim()
  const moodTag = asString(body.moodTag).trim() || null
  const receiptRaw = typeof body.receiptPath === 'string' ? body.receiptPath.trim() : ''
  const receiptPath = receiptRaw || null

  if (categoryId === null) return { error: failure('请选择分类') }
  const category = findCategory(categoryId)
  if (!category) return { error: failure('分类不存在') }
  if (category.userId != null && category.userId !== userId) {
    return { error: failure('无权使用该分类', 403) }
  }
  if (category.type !== 1) return { error: failure('日常流水仅支持支出类分类') }
  if (amount === null || amount <= 0) return { error: failure('金额必须大于 0') }
  if (amount > 99999999.99) return { error: failure('金额超出允许范围') }
  if (Math.abs(amount * 100 - Math.round(amount * 100)) > 1e-6) {
    return { error: failure('金额最多保留 2 位小数') }
  }
  if (!isValidDateString(recordDate)) return { error: failure('recordDate 格式需为 YYYY-MM-DD') }
  if (remark.length > 200) return { error: failure('备注最多 200 个字符') }
  if (receiptPath) {
    const match = SAFE_RECEIPT_PATTERN.exec(receiptPath)
    if (!match) return { error: failure('消费凭证文件名不合法') }
    if (Number(match[1]) !== userId) return { error: failure('无权关联他人的消费凭证', 403) }
  }

  return { payload: { categoryId, amount: round2(amount), recordDate, remark, moodTag, receiptPath } }
}

export function listRecords(request: MockRequest): MockResponse {
  const { filters, error } = dateFilters(request.query)
  if (error || !filters) return error ?? failure('查询参数不合法')

  const pageRaw = Number(request.query.get('page') ?? 1)
  const sizeRaw = Number(request.query.get('size') ?? 10)
  const page = Number.isFinite(pageRaw) && pageRaw > 0 ? Math.floor(pageRaw) : 1
  const size = Number.isFinite(sizeRaw) && sizeRaw > 0 ? Math.floor(sizeRaw) : 10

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
  const { payload, error } = readPayload(request.userId, asBody(request.body))
  if (error || !payload) return error ?? failure('参数不合法')

  const id = nextId('record')
  getDb().records.push({
    id,
    userId: request.userId,
    categoryId: payload.categoryId,
    type: 1,
    amount: payload.amount,
    recordDate: payload.recordDate,
    remark: payload.remark,
    moodTag: payload.moodTag ?? null,
    receiptPath: payload.receiptPath ?? null,
    source: 0,
    deleted: 0,
    deletedAt: null,
    createdAt: formatDateTime(new Date()),
  })
  touchUserActivity(request.userId)
  saveDb()
  return success({ id })
}

export function updateRecord(request: MockRequest): MockResponse {
  const id = pathId(request.path)
  if (id === null) return failure('账单 ID 不合法')
  const record = getDb().records.find((item) => item.id === id && item.deleted !== 1)
  if (!record) return failure('账单不存在')
  if (record.userId !== request.userId) return failure('无权操作他人的账单', 403)

  const { payload, error } = readPayload(request.userId, asBody(request.body))
  if (error || !payload) return error ?? failure('参数不合法')

  record.categoryId = payload.categoryId
  record.type = 1
  record.amount = payload.amount
  record.recordDate = payload.recordDate
  record.remark = payload.remark
  record.moodTag = payload.moodTag ?? null
  record.receiptPath = payload.receiptPath ?? null
  saveDb()
  return success(null)
}

export function deleteRecord(request: MockRequest): MockResponse {
  const id = pathId(request.path)
  if (id === null) return failure('账单 ID 不合法')
  const db = getDb()
  const record = db.records.find((item) => item.id === id && item.deleted !== 1)
  if (!record) return failure('账单不存在')
  if (record.userId !== request.userId) return failure('无权操作他人的账单', 403)

  record.deleted = 1
  record.deletedAt = formatDateTime(new Date())
  saveDb()
  return success(null)
}

export function listTrash(request: MockRequest): MockResponse {
  const pageRaw = Number(request.query.get('page') ?? 1)
  const sizeRaw = Number(request.query.get('size') ?? 10)
  const page = Number.isFinite(pageRaw) && pageRaw > 0 ? Math.floor(pageRaw) : 1
  const size = Number.isFinite(sizeRaw) && sizeRaw > 0 ? Math.floor(sizeRaw) : 10

  const matched = getDb()
    .records.filter((record) => record.userId === request.userId && record.type === 1 && record.deleted === 1)
    .sort((a, b) => (b.deletedAt ?? '').localeCompare(a.deletedAt ?? '') || b.id - a.id)
  const start = (page - 1) * size
  return success({
    total: matched.length,
    page,
    size,
    list: matched.slice(start, start + size).map(toRecordItem),
  })
}

export function restoreRecord(request: MockRequest): MockResponse {
  const id = pathId(request.path)
  if (id === null) return failure('账单 ID 不合法')
  const record = getDb().records.find((item) => item.id === id && item.deleted === 1)
  if (!record) return failure('回收站中不存在该账单')
  if (record.userId !== request.userId) return failure('无权操作他人的账单', 403)

  record.deleted = 0
  record.deletedAt = null
  saveDb()
  return success(null)
}

export function permanentDeleteRecord(request: MockRequest): MockResponse {
  const id = pathId(request.path)
  if (id === null) return failure('账单 ID 不合法')
  const db = getDb()
  const record = db.records.find((item) => item.id === id && item.deleted === 1)
  if (!record) return failure('回收站中不存在该账单')
  if (record.userId !== request.userId) return failure('无权操作他人的账单', 403)

  if (record.receiptPath) mockReceipts.delete(record.receiptPath)
  db.records = db.records.filter((item) => item.id !== id)
  saveDb()
  return success(null)
}

export function clearTrash(request: MockRequest): MockResponse {
  const db = getDb()
  for (const item of db.records) {
    if (item.userId === request.userId && item.deleted === 1 && item.receiptPath) {
      mockReceipts.delete(item.receiptPath)
    }
  }
  db.records = db.records.filter((item) => !(item.userId === request.userId && item.deleted === 1))
  saveDb()
  return success(null)
}

export function uploadReceipt(request: MockRequest): MockResponse {
  const raw = request.rawBody
  const file = raw instanceof FormData ? raw.get('file') : null
  if (!(file instanceof File) || file.size === 0) {
    return failure('请选择要上传的消费凭证图片')
  }
  if (file.size > 5 * 1024 * 1024) {
    return failure('消费凭证图片大小不能超过 5MB')
  }
  const extMatch = /\.(jpg|jpeg|png|webp)$/i.exec(file.name)
  if (!extMatch) {
    return failure('仅支持 jpg、jpeg、png、webp 格式的图片')
  }
  const ext = extMatch[1]!.toLowerCase()
  const uuid = Array.from({ length: 32 }, () => Math.floor(Math.random() * 16).toString(16)).join('')
  const filename = `u${request.userId}_${uuid}.${ext}`
  mockReceipts.set(filename, file)
  return success({
    receiptPath: filename,
    previewUrl: `/api/v1/records/receipts/${filename}`,
  })
}

export function previewReceipt(request: MockRequest): MockResponse {
  const rawName = decodeURIComponent(request.path.replace(/^\/records\/receipts\//, ''))
  const match = SAFE_RECEIPT_PATTERN.exec(rawName)
  if (!match) return failure('消费凭证文件名不合法')
  if (Number(match[1]) !== request.userId) return failure('无权访问该消费凭证', 403)
  const blob = mockReceipts.get(rawName)
  if (!blob) return failure('消费凭证不存在', 404)
  return {
    type: 'blob',
    blob,
    filename: rawName,
  }
}

export function exportRecords(request: MockRequest): MockResponse {
  const { filters, error } = dateFilters(request.query)
  if (error || !filters) return error ?? failure('查询参数不合法')

  const rows = filterRecords(request.userId, filters).map((record) => {
    const categoryName = getDb().categories.find((item) => item.id === record.categoryId)?.name ?? '未知分类'
    return [
      record.recordDate,
      categoryName,
      record.amount,
      SOURCE_TEXT[record.source],
      record.remark,
    ]
  })
  const blob = createXlsxBlob(['日期', '分类', '金额', '来源', '备注'], rows)
  return {
    type: 'blob',
    blob,
    filename: `CountDiary_export_${todayStr().replace(/-/g, '')}.xlsx`,
  }
}

export function downloadImportTemplate(): MockResponse {
  const blob = createXlsxBlob(
    ['消费日期(YYYY-MM-DD)', '支出分类', '金额', '消费标签(可选：刚需/社交/犒劳/冲动)', '备注(可选)'],
    [
      [todayStr(), '餐饮美食', 16.5, '刚需', '示例：一食堂牛肉面'],
      [todayStr(), '零食饮料', 12.0, '犒劳', '示例：冰美式'],
    ],
  )
  return {
    type: 'blob',
    blob,
    filename: 'CountDiary_import_template.xlsx',
  }
}

export function importRecords(request: MockRequest): MockResponse {
  const raw = request.rawBody
  const file = raw instanceof FormData ? raw.get('file') : null
  if (!(file instanceof File) || file.size === 0) {
    return failure('请上传需要导入的 Excel 文件')
  }
  if (!/\.(xlsx|xls)$/i.test(file.name)) {
    return failure('仅支持 .xlsx 或 .xls 格式的 Excel 文件')
  }
  if (file.size > 5 * 1024 * 1024) {
    return failure('上传文件大小不能超过 5MB')
  }

  const id = nextId('record')
  getDb().records.push({
    id,
    userId: request.userId,
    categoryId: 1,
    type: 1,
    amount: 16.5,
    recordDate: todayStr(),
    remark: `Mock 导入示例 (${file.name})`,
    moodTag: '刚需',
    receiptPath: null,
    source: 3,
    deleted: 0,
    deletedAt: null,
    createdAt: formatDateTime(new Date()),
  })
  touchUserActivity(request.userId)
  saveDb()
  return success({
    success: true,
    totalRows: 1,
    importedCount: 1,
    errorCount: 0,
    errors: [],
  })
}
