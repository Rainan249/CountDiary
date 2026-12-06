import type {
  IdResult,
  VaultGoal,
  VaultGoalPayload,
  VaultGoalUpdatePayload,
  VaultRecordPayload,
  VaultSummary,
  VaultTransferPayload,
  VaultTransferResult,
} from '@/types'
import { request } from './request'

export function getVaultSummary(): Promise<VaultSummary> {
  return request<VaultSummary>({ url: '/vault/summary', method: 'get' })
}

export function getVaultGoals(): Promise<VaultGoal[]> {
  return request<VaultGoal[]>({ url: '/vault/goals', method: 'get' })
}

export function createVaultGoal(payload: VaultGoalPayload): Promise<IdResult> {
  return request<IdResult>({ url: '/vault/goals', method: 'post', data: payload })
}

export function updateVaultGoal(id: number, payload: VaultGoalUpdatePayload): Promise<null> {
  return request<null>({ url: `/vault/goals/${id}`, method: 'put', data: payload })
}

export function deleteVaultGoal(id: number): Promise<null> {
  return request<null>({ url: `/vault/goals/${id}`, method: 'delete' })
}

export function createVaultRecord(payload: VaultRecordPayload): Promise<IdResult> {
  return request<IdResult>({ url: '/vault/records', method: 'post', data: payload })
}

export function deleteVaultRecord(id: number): Promise<null> {
  return request<null>({ url: `/vault/records/${id}`, method: 'delete' })
}

export function transferSurplus(payload: VaultTransferPayload = {}): Promise<VaultTransferResult> {
  return request<VaultTransferResult>({ url: '/vault/transfer-surplus', method: 'post', data: payload })
}

export const vaultApi = {
  summary: getVaultSummary,
  goals: getVaultGoals,
  createGoal: createVaultGoal,
  updateGoal: updateVaultGoal,
  deleteGoal: deleteVaultGoal,
  create: createVaultRecord,
  remove: deleteVaultRecord,
  transferSurplus,
}
