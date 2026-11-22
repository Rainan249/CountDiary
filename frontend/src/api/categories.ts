import type { Category, CategoryQuery } from '@/types'
import { request } from './request'

export function listCategories(params: CategoryQuery = {}): Promise<Category[]> {
  return request<Category[]>({ url: '/categories', method: 'get', params })
}

export const categoryApi = { list: listCategories }
