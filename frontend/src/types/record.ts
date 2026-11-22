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
  source: RecordSource
  /** YYYY-MM-DD HH:mm:ss */
  createdAt: string
}

/** 分页查询账单参数 */
export interface RecordQuery extends PageQuery {
  startDate?: string
  endDate?: string
  type?: RecordType
  categoryId?: number
  keyword?: string
}

/** 新增 / 修改账单入参 */
export interface RecordPayload {
  categoryId: number
  type: RecordType
  amount: number
  recordDate: string
  remark?: string
}

/** 导出 Excel 的筛选参数（无分页） */
export type RecordExportQuery = Omit<RecordQuery, keyof PageQuery>
