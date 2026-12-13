import type {
  AdminDefaultAiConfig,
  AdminDefaultAiConfigSavePayload,
  AdminOverview,
  AdminUser,
  AdminUserCreatePayload,
  AdminUserQuery,
  AdminUserUpdatePayload,
  Category,
  CategoryPayload,
  CategoryQuery,
  FetchModelsDTO,
  IdResult,
  PageResult,
} from '@/types'
import { request } from './request'

function listUsers(query: AdminUserQuery): Promise<PageResult<AdminUser>> {
  return request<PageResult<AdminUser>>({ url: '/admin/users', method: 'get', params: query })
}

function getOverview(): Promise<AdminOverview> {
  return request<AdminOverview>({ url: '/admin/overview', method: 'get' })
}

function createUser(payload: AdminUserCreatePayload): Promise<IdResult> {
  return request<IdResult>({ url: '/admin/users', method: 'post', data: payload })
}

function updateUser(id: number, payload: AdminUserUpdatePayload): Promise<null> {
  return request<null>({ url: `/admin/users/${id}`, method: 'put', data: payload })
}

function deleteUser(id: number): Promise<null> {
  return request<null>({ url: `/admin/users/${id}`, method: 'delete' })
}

function updateStatus(id: number, status: 0 | 1): Promise<null> {
  return request<null>({ url: `/admin/users/${id}/status`, method: 'patch', data: { status } })
}

function resetPassword(id: number): Promise<null> {
  return request<null>({ url: `/admin/users/${id}/reset-password`, method: 'post' })
}

function sendUserNotice(id: number, content: string): Promise<null> {
  return request<null>({ url: `/admin/users/${id}/notice`, method: 'post', data: { content } })
}

function getDefaultAiConfig(): Promise<AdminDefaultAiConfig> {
  return request<AdminDefaultAiConfig>({ url: '/admin/ai-default', method: 'get' })
}

function saveDefaultAiConfig(payload: AdminDefaultAiConfigSavePayload): Promise<null> {
  return request<null>({ url: '/admin/ai-default', method: 'put', data: payload })
}

function fetchDefaultAiModels(payload: FetchModelsDTO): Promise<string[]> {
  return request<string[]>({ url: '/admin/ai-default/models', method: 'post', data: payload })
}

function listCategories(params: CategoryQuery = {}): Promise<Category[]> {
  return request<Category[]>({ url: '/admin/categories', method: 'get', params })
}

function createCategory(payload: CategoryPayload): Promise<IdResult> {
  return request<IdResult>({ url: '/admin/categories', method: 'post', data: payload })
}

function updateCategory(id: number, payload: CategoryPayload): Promise<null> {
  return request<null>({ url: `/admin/categories/${id}`, method: 'put', data: payload })
}

function deleteCategory(id: number): Promise<null> {
  return request<null>({ url: `/admin/categories/${id}`, method: 'delete' })
}

export const adminApi = {
  getOverview,
  listUsers,
  createUser,
  updateUser,
  deleteUser,
  updateStatus,
  resetPassword,
  sendUserNotice,
  getDefaultAiConfig,
  saveDefaultAiConfig,
  fetchDefaultAiModels,
  listCategories,
  createCategory,
  updateCategory,
  deleteCategory,
}

export { getOverview as getAdminOverview, listUsers as listAdminUsers }
