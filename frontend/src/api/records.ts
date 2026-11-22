import type {
  IdResult,
  PageResult,
  RecordExportQuery,
  RecordItem,
  RecordPayload,
  RecordQuery,
} from '@/types'
import { request, requestBlob } from './request'

export function listRecords(params: RecordQuery = {}): Promise<PageResult<RecordItem>> {
  return request<PageResult<RecordItem>>({ url: '/records', method: 'get', params })
}

export function createRecord(payload: RecordPayload): Promise<IdResult> {
  return request<IdResult>({ url: '/records', method: 'post', data: payload })
}

export function updateRecord(id: number, payload: RecordPayload): Promise<null> {
  return request<null>({ url: `/records/${id}`, method: 'put', data: payload })
}

export function deleteRecord(id: number): Promise<null> {
  return request<null>({ url: `/records/${id}`, method: 'delete' })
}

export function exportRecords(params: RecordExportQuery = {}): Promise<{ blob: Blob; filename: string | null }> {
  return requestBlob({ url: '/records/export', method: 'get', params })
}

/** 触发浏览器下载，文件名优先使用 Content-Disposition */
export async function downloadRecordsExcel(params: RecordExportQuery = {}): Promise<void> {
  const { blob, filename } = await exportRecords(params)
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = filename ?? 'ledger_export.xlsx'
  anchor.click()
  URL.revokeObjectURL(url)
}

export const recordApi = {
  list: listRecords,
  create: createRecord,
  update: updateRecord,
  remove: deleteRecord,
  export: exportRecords,
  download: downloadRecordsExcel,
}
