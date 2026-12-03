import type {
  IdResult,
  VaultGoalPayload,
  VaultRecordPayload,
  VaultSummary,
  VaultTransferPayload,
  VaultTransferResult,
} from '@/types'
import { request } from './request'

export function getVaultSummary(): Promise<VaultSummary> {
  return request<VaultSummary>({ url: '/vault/summary', method: 'get' })
}

export function createVaultRecord(payload: VaultRecordPayload): Promise<IdResult> {
  return request<IdResult>({ url: '/vault/records', method: 'post', data: payload })
}

export function deleteVaultRecord(id: number): Promise<null> {
  return request<null>({ url: `/vault/records/${id}`, method: 'delete' })
}

export function saveVaultGoal(payload: VaultGoalPayload): Promise<null> {
  return request<null>({ url: '/vault/goal', method: 'put', data: payload })
}

export function transferSurplus(payload: VaultTransferPayload = {}): Promise<VaultTransferResult> {
  return request<VaultTransferResult>({ url: '/vault/transfer-surplus', method: 'post', data: payload })
}

export const vaultApi = {
  summary: getVaultSummary,
  create: createVaultRecord,
  remove: deleteVaultRecord,
  saveGoal: saveVaultGoal,
  transferSurplus,
}
