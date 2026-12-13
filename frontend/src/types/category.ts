import type { RecordType } from './common'

/** 分类实体（系统分类 + 用户自定义分类） */
export interface Category {
  id: number
  name: string
  type: RecordType
  /** 图标标识，如 Utensils / Coffee */
  icon: string
  /** 十六进制色值，如 #FF6B6B */
  color: string
  sortOrder: number
  /** 1-核心内置分类不可删除，0-可管理 */
  isSystem?: number
  /** true-当前用户自定义分类，false-系统分类 */
  custom?: boolean
}

/** GET /categories 查询参数 */
export interface CategoryQuery {
  type?: RecordType
}

/** 新增 / 修改分类入参 */
export interface CategoryPayload {
  name: string
  type: RecordType
  icon: string
  color: string
  sortOrder?: number
}
