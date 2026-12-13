/** 收支类型：1-支出，2-收入 */
export type RecordType = 1 | 2

/** 账单快捷时间范围 */
export type RecordRange = 'today' | 'week' | 'month' | 'year' | 'all'

/** 账单来源：0-手动录入，1-固定模板生成，2-AI助手记账，3-Excel导入 */
export type RecordSource = 0 | 1 | 2 | 3

/** 后端统一响应包装（文件下载与 SSE 除外） */
export interface Result<T> {
  code: number
  message: string
  data: T
}

/** 分页响应体 */
export interface PageResult<T> {
  total: number
  page: number
  size: number
  list: T[]
}

/** 仅含主键的响应体（新增类接口） */
export interface IdResult {
  id: number
}

export interface PageQuery {
  page?: number
  size?: number
}
