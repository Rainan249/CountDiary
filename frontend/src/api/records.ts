import type {
  IdResult,
  PageQuery,
  PageResult,
  ReceiptUploadResult,
  RecordExportQuery,
  RecordImportResult,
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

export function listTrashRecords(params: PageQuery = {}): Promise<PageResult<RecordItem>> {
  return request<PageResult<RecordItem>>({ url: '/records/trash', method: 'get', params })
}

export function restoreRecord(id: number): Promise<null> {
  return request<null>({ url: `/records/${id}/restore`, method: 'post' })
}

export function permanentDeleteRecord(id: number): Promise<null> {
  return request<null>({ url: `/records/${id}/permanent`, method: 'delete' })
}

export function clearTrashRecords(): Promise<null> {
  return request<null>({ url: '/records/trash', method: 'delete' })
}

export function uploadReceipt(file: File): Promise<ReceiptUploadResult> {
  const formData = new FormData()
  formData.append('file', file)
  return request<ReceiptUploadResult>({
    url: '/records/receipt',
    method: 'post',
    data: formData,
    headers: { 'Content-Type': 'multipart/form-data' },
  })
}

export async function fetchReceiptBlob(receiptPath: string): Promise<Blob> {
  const { blob } = await requestBlob({
    url: `/records/receipts/${encodeURIComponent(receiptPath)}`,
    method: 'get',
  })
  return blob
}

export function exportRecords(params: RecordExportQuery = {}): Promise<{ blob: Blob; filename: string | null }> {
  return requestBlob({ url: '/records/export', method: 'get', params })
}

export async function downloadImportTemplate(): Promise<void> {
  const { blob, filename } = await requestBlob({ url: '/records/import-template', method: 'get' })
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = filename ?? 'CountDiary_import_template.xlsx'
  anchor.style.display = 'none'
  document.body.appendChild(anchor)
  try {
    anchor.click()
  } finally {
    anchor.remove()
    window.setTimeout(() => URL.revokeObjectURL(url), 1000)
  }
}

export function importRecords(file: File): Promise<RecordImportResult> {
  const formData = new FormData()
  formData.append('file', file)
  return request<RecordImportResult>({
    url: '/records/import',
    method: 'post',
    data: formData,
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 60000,
  })
}

/** 拉取筛选条件下的全部账单（自动翻页，供预览与周期汇总使用） */
export async function listAllRecords(params: RecordExportQuery = {}): Promise<RecordItem[]> {
  const size = 100
  const firstPage = await listRecords({ ...params, page: 1, size })
  let list = firstPage.list
  const pageSize = firstPage.size || size
  const pageCount = Math.ceil(firstPage.total / pageSize)
  if (pageCount > 1) {
    const rest = await Promise.all(
      Array.from({ length: pageCount - 1 }, (_, index) =>
        listRecords({ ...params, page: index + 2, size: pageSize }),
      ),
    )
    for (const page of rest) list = list.concat(page.list)
  }
  return list
}

/** 触发浏览器下载，文件名优先使用 Content-Disposition */
export async function downloadRecordsExcel(params: RecordExportQuery = {}): Promise<void> {
  const { blob, filename } = await exportRecords(params)
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = filename ?? 'CountDiary_export.xlsx'
  anchor.style.display = 'none'
  document.body.appendChild(anchor)
  try {
    anchor.click()
  } finally {
    anchor.remove()
    window.setTimeout(() => URL.revokeObjectURL(url), 1000)
  }
}

export const recordApi = {
  list: listRecords,
  listAll: listAllRecords,
  create: createRecord,
  update: updateRecord,
  remove: deleteRecord,
  listTrash: listTrashRecords,
  restore: restoreRecord,
  permanentDelete: permanentDeleteRecord,
  clearTrash: clearTrashRecords,
  uploadReceipt,
  fetchReceiptBlob,
  downloadImportTemplate,
  importRecords,
  export: exportRecords,
  download: downloadRecordsExcel,
}
