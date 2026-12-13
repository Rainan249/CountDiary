import type { Category, RecordType, Result } from '@/types'
import { asBody, asNumber, asString, failure, pathId, success } from './http'
import type { MockRequest, MockResponse } from './http'
import { getDb, saveDb } from './db'
import type { StoredCategory } from './db'

const ICON_RE = /^[A-Za-z0-9_-]{1,50}$/
const COLOR_RE = /^#[0-9A-Fa-f]{6}$/

function toVO(item: StoredCategory): Category {
  const isSystem = item.isSystem ?? (item.id <= 13 && !item.userId ? 1 : 0)
  return {
    id: item.id,
    name: item.name,
    type: item.type,
    icon: item.icon,
    color: item.color,
    sortOrder: item.sortOrder,
    isSystem,
    custom: item.userId != null,
  }
}

function sortCategories(a: StoredCategory, b: StoredCategory): number {
  const sysA = a.isSystem ?? (a.id <= 13 && !a.userId ? 1 : 0)
  const sysB = b.isSystem ?? (b.id <= 13 && !b.userId ? 1 : 0)
  return sysB - sysA || a.sortOrder - b.sortOrder || a.id - b.id
}

function nextCategoryId(): number {
  const ids = getDb().categories.map((c) => c.id)
  return (ids.length ? Math.max(...ids) : 13) + 1
}

function isReferenced(categoryId: number): boolean {
  const db = getDb()
  return (
    db.records.some((r) => r.categoryId === categoryId) ||
    db.templates.some((t) => t.categoryId === categoryId)
  )
}

function parseBody(body: Record<string, unknown>): {
  payload?: { name: string; type: RecordType; icon: string; color: string; sortOrder?: number }
  error?: Result<null>
} {
  const name = asString(body.name).trim()
  const type = asNumber(body.type)
  const icon = asString(body.icon).trim()
  const color = asString(body.color).trim()
  const sortOrderRaw = body.sortOrder === undefined || body.sortOrder === null ? undefined : asNumber(body.sortOrder)

  if (!name) return { error: failure('分类名称不能为空') }
  if (name.length > 20) return { error: failure('分类名称最长 20 个字符') }
  if (type !== 1 && type !== 2) return { error: failure('收支类型仅支持 1（支出）或 2（收入）') }
  if (!ICON_RE.test(icon)) return { error: failure('图标标识格式不合法') }
  if (!COLOR_RE.test(color)) return { error: failure('颜色需为 #RRGGBB 六位十六进制格式') }
  if (sortOrderRaw !== undefined && (sortOrderRaw === null || sortOrderRaw < 0 || sortOrderRaw > 9999)) {
    return { error: failure('排序值需在 0-9999 之间') }
  }

  return {
    payload: {
      name,
      type,
      icon,
      color: color.toUpperCase(),
      sortOrder: sortOrderRaw === undefined ? undefined : Math.floor(sortOrderRaw),
    },
  }
}

function requireAdmin(userId: number): Result<null> | null {
  const user = getDb().users.find((item) => item.id === userId)
  if (!user || user.role !== 1) return failure('需要管理员权限', 403)
  return null
}

export function listCategories(request: MockRequest): MockResponse {
  const typeParam = request.query.get('type')
  if (typeParam !== null && typeParam !== '' && typeParam !== '1' && typeParam !== '2') {
    return failure('收支类型不合法')
  }
  const type: RecordType = typeParam === '2' ? 2 : 1
  const matched = getDb()
    .categories.filter((item) => item.type === type && (item.userId == null || item.userId === request.userId))
    .sort(sortCategories)
    .map(toVO)
  return success(matched)
}

export function createCategory(request: MockRequest): MockResponse {
  const { payload, error } = parseBody(asBody(request.body))
  if (error || !payload) return error ?? failure('参数不合法')

  const db = getDb()
  const dup = db.categories.some(
    (c) =>
      c.type === payload.type &&
      c.name === payload.name &&
      (c.userId == null || c.userId === request.userId),
  )
  if (dup) return failure('同类型下已存在同名分类')

  const id = nextCategoryId()
  const maxSort = db.categories
    .filter((c) => c.type === payload.type && (c.userId == null || c.userId === request.userId))
    .reduce((m, c) => Math.max(m, c.sortOrder), 0)
  db.categories.push({
    id,
    userId: request.userId,
    isSystem: 0,
    name: payload.name,
    type: payload.type,
    icon: payload.icon,
    color: payload.color,
    sortOrder: payload.sortOrder ?? maxSort + 1,
  })
  saveDb()
  return success({ id })
}

export function updateCategory(request: MockRequest): MockResponse {
  const id = pathId(request.path)
  if (id === null) return failure('分类 ID 不合法')
  const db = getDb()
  const item = db.categories.find((c) => c.id === id)
  if (!item) return failure('分类不存在')
  if (item.userId == null) return failure('系统分类不可修改', 403)
  if (item.userId !== request.userId) return failure('无权操作该分类', 403)

  const { payload, error } = parseBody(asBody(request.body))
  if (error || !payload) return error ?? failure('参数不合法')
  if (payload.type !== item.type && isReferenced(id)) {
    return failure('该分类已被账单或固定支出模板引用，无法修改收支类型')
  }
  const dup = db.categories.some(
    (c) =>
      c.id !== id &&
      c.type === payload.type &&
      c.name === payload.name &&
      (c.userId == null || c.userId === request.userId),
  )
  if (dup) return failure('同类型下已存在同名分类')

  item.name = payload.name
  item.type = payload.type
  item.icon = payload.icon
  item.color = payload.color
  if (payload.sortOrder !== undefined) item.sortOrder = payload.sortOrder
  saveDb()
  return success(null)
}

export function deleteCategory(request: MockRequest): MockResponse {
  const id = pathId(request.path)
  if (id === null) return failure('分类 ID 不合法')
  const db = getDb()
  const item = db.categories.find((c) => c.id === id)
  if (!item) return failure('分类不存在')
  if (item.userId == null) return failure('系统分类不可删除', 403)
  if (item.userId !== request.userId) return failure('无权操作该分类', 403)
  if (isReferenced(id)) return failure('该分类已被账单（含回收站）或固定模板引用，无法删除')

  db.categories = db.categories.filter((c) => c.id !== id)
  saveDb()
  return success(null)
}

export function adminListCategories(request: MockRequest): MockResponse {
  const denied = requireAdmin(request.userId)
  if (denied) return denied
  const typeParam = request.query.get('type')
  if (typeParam !== null && typeParam !== '' && typeParam !== '1' && typeParam !== '2') {
    return failure('收支类型不合法')
  }
  const filterType = typeParam === '1' ? 1 : typeParam === '2' ? 2 : null
  const list = getDb()
    .categories.filter((c) => c.userId == null && (filterType === null || c.type === filterType))
    .sort((a, b) => a.type - b.type || sortCategories(a, b))
    .map(toVO)
  return success(list)
}

export function adminCreateCategory(request: MockRequest): MockResponse {
  const denied = requireAdmin(request.userId)
  if (denied) return denied
  const { payload, error } = parseBody(asBody(request.body))
  if (error || !payload) return error ?? failure('参数不合法')

  const db = getDb()
  const dup = db.categories.some(
    (c) => c.userId == null && c.type === payload.type && c.name === payload.name,
  )
  if (dup) return failure('系统分类中已存在同名分类')

  const id = nextCategoryId()
  const maxSort = db.categories
    .filter((c) => c.userId == null && c.type === payload.type)
    .reduce((m, c) => Math.max(m, c.sortOrder), 0)
  db.categories.push({
    id,
    userId: null,
    isSystem: 0,
    name: payload.name,
    type: payload.type,
    icon: payload.icon,
    color: payload.color,
    sortOrder: payload.sortOrder ?? maxSort + 1,
  })
  saveDb()
  return success({ id })
}

export function adminUpdateCategory(request: MockRequest): MockResponse {
  const denied = requireAdmin(request.userId)
  if (denied) return denied
  const id = pathId(request.path)
  if (id === null) return failure('分类 ID 不合法')
  const db = getDb()
  const item = db.categories.find((c) => c.id === id)
  if (!item) return failure('分类不存在')
  if (item.userId != null) return failure('仅支持管理系统分类')

  const { payload, error } = parseBody(asBody(request.body))
  if (error || !payload) return error ?? failure('参数不合法')
  const isCore = (item.isSystem ?? (item.id <= 13 ? 1 : 0)) === 1
  if (payload.type !== item.type) {
    if (isCore) return failure('核心内置分类不可修改收支类型')
    if (isReferenced(id)) return failure('该分类已被账单或固定支出模板引用，无法修改收支类型')
  }
  const dup = db.categories.some(
    (c) => c.id !== id && c.userId == null && c.type === payload.type && c.name === payload.name,
  )
  if (dup) return failure('系统分类中已存在同名分类')

  item.name = payload.name
  item.type = payload.type
  item.icon = payload.icon
  item.color = payload.color
  if (payload.sortOrder !== undefined) item.sortOrder = payload.sortOrder
  saveDb()
  return success(null)
}

export function adminDeleteCategory(request: MockRequest): MockResponse {
  const denied = requireAdmin(request.userId)
  if (denied) return denied
  const id = pathId(request.path)
  if (id === null) return failure('分类 ID 不合法')
  const db = getDb()
  const item = db.categories.find((c) => c.id === id)
  if (!item) return failure('分类不存在')
  if (item.userId != null) return failure('仅支持管理系统分类')
  const isCore = (item.isSystem ?? (item.id <= 13 ? 1 : 0)) === 1
  if (isCore) return failure('核心内置分类不可删除')
  if (isReferenced(id)) return failure('该分类已被账单（含回收站）或固定模板引用，无法删除')

  db.categories = db.categories.filter((c) => c.id !== id)
  saveDb()
  return success(null)
}
