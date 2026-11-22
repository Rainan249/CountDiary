/** 周期性固定支出模板 */
export interface RecurringTemplate {
  id: number
  categoryId: number
  categoryName: string
  categoryColor: string
  title: string
  amount: number
  /** 每月扣款日 1-31 */
  billingDay: number
  /** 1-自动生成，0-仅手动触发 */
  autoGenerate: 0 | 1
  /** 最近自动入账月份 YYYY-MM，未生成过为 null */
  lastGeneratedMonth: string | null
  remark: string
}

/** 新增 / 修改模板入参 */
export interface TemplatePayload {
  categoryId: number
  title: string
  amount: number
  billingDay: number
  autoGenerate: 0 | 1
  remark?: string
}

/** 手动一键生成账单入参（可选日期） */
export interface TemplateTriggerPayload {
  /** YYYY-MM-DD，不传默认当天 */
  recordDate?: string
}

export interface TemplateTriggerResult {
  recordId: number
}
