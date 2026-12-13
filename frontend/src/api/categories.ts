import type { Category, CategoryPayload, CategoryQuery, IdResult } from '@/types'
import { request } from './request'

export function listCategories(params: CategoryQuery = {}): Promise<Category[]> {
  return request<Category[]>({ url: '/categories', method: 'get', params })
}

export function createCategory(payload: CategoryPayload): Promise<IdResult> {
  return request<IdResult>({ url: '/categories', method: 'post', data: payload })
}

export function updateCategory(id: number, payload: CategoryPayload): Promise<null> {
  return request<null>({ url: `/categories/${id}`, method: 'put', data: payload })
}

export function deleteCategory(id: number): Promise<null> {
  return request<null>({ url: `/categories/${id}`, method: 'delete' })
}

export const categoryApi = {
  list: listCategories,
  create: createCategory,
  update: updateCategory,
  remove: deleteCategory,
}
