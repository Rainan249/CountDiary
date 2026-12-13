import type { RecordItem } from './record'

/** POST /ai/chat 请求体 */
export interface ChatPayload {
  /** 前端生成的会话 UUID，用于多轮追问记忆 */
  conversationId: string
  message: string
}

/** SSE 文本增量帧 */
export interface AiTextEvent {
  type: 'text'
  content: string
}

/** SSE 动作帧 content：账单创建或小金库更新 */
export type AiActionRefreshContent = 'RECORD_CREATED' | 'VAULT_UPDATED'

/** SSE 动作帧：出现时前端应静默刷新对应数据 */
export interface AiActionRefreshEvent {
  type: 'action_refresh'
  content: AiActionRefreshContent
}

/** SSE 记账回执帧：携带刚入库的精确账单，直接用于打印小票 */
export interface AiRecordCreatedEvent {
  type: 'record_created'
  record: RecordItem
}

export type AiStreamEvent = AiTextEvent | AiActionRefreshEvent | AiRecordCreatedEvent

/** 流式对话回调 */
export interface AiStreamHandlers {
  onEvent?: (event: AiStreamEvent) => void
  /** 文本增量 */
  onText?: (content: string) => void
  /** 收到 record_created 时触发，直接展示热敏小票 */
  onReceipt?: (record: RecordItem) => void
  /** 收到 action_refresh 时触发，用于静默刷新 */
  onRefresh?: (content: AiActionRefreshEvent['content']) => void
  onDone?: () => void
  onError?: (error: Error) => void
}

/** 生成月度诊断报告入参 */
export interface DiagnosisPayload {
  /** YYYY-MM */
  month: string
  /** true 时强制重新生成 */
  forceRefresh?: boolean
}

/** 月度消费诊断报告 */
export interface DiagnosisReport {
  reportId: number
  /** YYYY-MM */
  targetMonth: string
  /** Markdown 文本 */
  content: string
  /** YYYY-MM-DD HH:mm:ss */
  createdAt: string
}

/** 当前用户 AI 模型配置 */
export interface AiConfig {
  /** OpenAI 兼容接口地址 */
  baseUrl: string
  /** 已保存时返回脱敏密钥，如 sk-****89ab */
  apiKey: string
  hasApiKey: boolean
  modelName: string
  /** 是否正回退使用管理员统一配置的默认 AI */
  usingDefault?: boolean
  /** 管理员是否已开启全站默认 AI */
  defaultAvailable?: boolean
  /** 全站默认 AI 模型名 */
  defaultModelName?: string
}

/** 保存 AI 模型配置入参 */
export interface AiConfigSaveDTO {
  baseUrl: string
  /** 包含 **** 时表示沿用原密钥 */
  apiKey: string
  modelName: string
}

/** POST /ai/budget-suggestion 请求体 */
export interface BudgetSuggestionPayload {
  /** YYYY-MM */
  targetMonth: string
}

/** AI 预算建议中的单个分类 */
export interface BudgetSuggestionItem {
  categoryId: number
  categoryName: string
  categoryIcon: string
  color: string
  /** 历史月均支出 */
  averageMonthlyAmount: number
  suggestedAmount: number
  reason: string
}

/** AI 分类预算建议 */
export interface BudgetSuggestion {
  /** YYYY-MM */
  targetMonth: string
  totalSuggested: number
  /** 参与统计的有账单自然月数量 */
  historyMonths: number
  summary: string
  categories: BudgetSuggestionItem[]
}

/** 拉取可用模型入参 */
export interface FetchModelsDTO {
  baseUrl: string
  /** 包含 **** 时后端使用已存密钥 */
  apiKey: string
}
