import { success, failure } from './http'
import type { MockRequest, MockResponse } from './http'
import { getDb } from './db'

export function listCategories(request: MockRequest): MockResponse {
  const typeParam = request.query.get('type')
  const db = getDb()
  if (typeParam === null || typeParam === '') {
    return success(
      db.categories.filter((item) => item.type === 1).sort((a, b) => a.sortOrder - b.sortOrder),
    )
  }
  if (typeParam !== '1' && typeParam !== '2') return failure('收支类型不合法')
  const type = typeParam === '1' ? 1 : 2
  return success(db.categories.filter((item) => item.type === type).sort((a, b) => a.sortOrder - b.sortOrder))
}
