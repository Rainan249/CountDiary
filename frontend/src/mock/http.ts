import type { Result } from '@/types'

export type MockMethod = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'

export interface MockRequest {
  method: MockMethod
  /** 已去掉 /api/v1 前缀，如 /records/1 */
  path: string
  query: URLSearchParams
  body: Record<string, unknown>
  rawBody?: unknown
  /** 由 Authorization 解析出的当前用户，受保护路由必然 > 0 */
  userId: number
}

export interface MockBlobResponse {
  type: 'blob'
  blob: Blob
  filename: string
}

export type MockResponse = Result<unknown> | MockBlobResponse
export type MockHandler = (request: MockRequest) => MockResponse | Promise<MockResponse>

export function success<T>(data: T): Result<T> {
  return { code: 200, message: 'success', data }
}

export function failure(message: string, code = 400): Result<null> {
  return { code, message, data: null }
}

export function asBody(value: unknown): Record<string, unknown> {
  return typeof value === 'object' && value !== null ? (value as Record<string, unknown>) : {}
}

export function asString(value: unknown): string {
  return typeof value === 'string' ? value : ''
}

export function asNumber(value: unknown): number | null {
  const parsed =
    typeof value === 'number' ? value : typeof value === 'string' && value.trim() !== '' ? Number(value) : Number.NaN
  return Number.isFinite(parsed) ? parsed : null
}

export function isMockBlob(response: MockResponse): response is MockBlobResponse {
  return (response as MockBlobResponse).type === 'blob'
}

export function pathId(path: string): number | null {
  const match = /\/(\d+)(?:\/|$)/.exec(path)
  if (!match) return null
  const id = Number(match[1])
  return Number.isFinite(id) ? id : null
}
