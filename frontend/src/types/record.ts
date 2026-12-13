import type { PageQuery, RecordSource, RecordType } from './common'

/** 账单列表项 */
export interface RecordItem {
  id: number
  categoryId: number
  categoryName: string
  categoryIcon: string
  categoryColor: string
  type: RecordType
  /** 金额，两位小数 */
  amount: number
  /** YYYY-MM-DD */
  recordDate: string
  remark: string
  moodTag?: string | null
  receiptPath?: string | null
  source: RecordSource
  /** YYYY-MM-DD HH:mm:ss */
  createdAt: string
  /** 移入回收站时间 YYYY-MM-DD HH:mm:ss，正常账单为 null */
  deletedAt?: string | null
}

/** 分页查询账单参数 */
export interface RecordQuery extends PageQuery {
  startDate?: string
  endDate?: string
  categoryId?: number
  keyword?: string
  moodTag?: string
}

/** 新增 / 修改账单入参（固定为支出） */
export interface RecordPayload {
  categoryId: number
  amount: number
  recordDate: string
  remark?: string
  moodTag?: string
  receiptPath?: string | null
}

/** 上传消费凭证返回结果 */
export interface ReceiptUploadResult {
  receiptPath: string
  previewUrl: string
}

/** 批量导入单行错误明细 */
export interface RecordImportError {
  rowNum: number
  reason: string
}

/** 批量导入结果统计 */
export interface RecordImportResult {
  success: boolean
  totalRows: number
  importedCount: number
  errorCount: number
  errors: RecordImportError[]
}

/** 导出 Excel 的筛选参数（无分页） */
export type RecordExportQuery = Omit<RecordQuery, keyof PageQuery>
