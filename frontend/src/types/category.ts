import type { RecordType } from './common'

/** 系统内置分类（13 项，后端只读） */
export interface Category {
  id: number
  name: string
  type: RecordType
  /** 图标标识，如 Utensils / Coffee */
  icon: string
  /** 十六进制色值，如 #FF6B6B */
  color: string
  sortOrder: number
}

/** GET /categories 查询参数 */
export interface CategoryQuery {
  type?: RecordType
}
