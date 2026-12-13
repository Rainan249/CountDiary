import type {
  AiConfig,
  AiConfigSaveDTO,
  AiStreamEvent,
  AiStreamHandlers,
  BudgetSuggestion,
  BudgetSuggestionPayload,
  ChatPayload,
  DiagnosisPayload,
  DiagnosisReport,
  FetchModelsDTO,
  RecordItem,
} from '@/types'
import { getToken } from '@/utils/token'
import { streamChat as mockStreamChat } from '@/mock/ai'
import { API_BASE_URL, USE_MOCK } from './config'
import { handleUnauthorized, request } from './request'

export function createConversationId(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (char) => {
    const value = Math.floor(Math.random() * 16)
    const digit = char === 'x' ? value : (value & 0x3) | 0x8
    return digit.toString(16)
  })
}

function toStreamEvent(value: unknown): AiStreamEvent | null {
  if (!value || typeof value !== 'object') return null
  if (!('type' in value) || typeof value.type !== 'string') return null
  if (value.type === 'record_created' && 'record' in value && value.record && typeof value.record === 'object') {
    const rec = value.record as Partial<RecordItem>
    if (typeof rec.id === 'number' && typeof rec.amount === 'number' && typeof rec.categoryName === 'string') {
      return { type: 'record_created', record: rec as RecordItem }
    }
    return null
  }
  if (!('content' in value) || typeof value.content !== 'string') return null
  if (value.type === 'text') return { type: 'text', content: value.content }
  if (value.type === 'action_refresh'
    && (value.content === 'RECORD_CREATED' || value.content === 'VAULT_UPDATED')) {
    return { type: 'action_refresh', content: value.content }
  }
  return null
}

function emit(event: AiStreamEvent, handlers: AiStreamHandlers): void {
  handlers.onEvent?.(event)
  if (event.type === 'text') handlers.onText?.(event.content)
  else if (event.type === 'record_created') handlers.onReceipt?.(event.record)
  else handlers.onRefresh?.(event.content)
}

/** 解析单个 SSE 帧，返回是否遇到 [DONE] 以及是否输出了文本 */
function dispatchFrame(
  frame: string,
  handlers: AiStreamHandlers,
): { done: boolean; hasText: boolean } {
  let done = false
  let hasText = false
  for (const line of frame.split('\n')) {
    const trimmed = line.trim()
    if (!trimmed.startsWith('data:')) continue
    const raw = trimmed.slice(5).trim()
    if (raw === '[DONE]') {
      done = true
      continue
    }
    try {
      const event = toStreamEvent(JSON.parse(raw))
      if (event) {
        if (event.type === 'text' && event.content.length > 0) hasText = true
        emit(event, handlers)
      }
    } catch {
      // 忽略非 JSON 的心跳/注释帧
    }
  }
  return { done, hasText }
}

/**
 * AI 对话（SSE 流式）。Mock 模式直接走本地流；
 * 真实后端使用 fetch 读取 text/event-stream。
 */
export async function chat(
  payload: ChatPayload,
  handlers: AiStreamHandlers,
  signal?: AbortSignal,
): Promise<void> {
  if (USE_MOCK) {
    await mockStreamChat(payload, handlers, signal)
    return
  }

  const token = getToken()
  let response: Response
  try {
    response = await fetch(`${API_BASE_URL}/ai/chat`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'text/event-stream',
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
      },
      body: JSON.stringify(payload),
      signal,
    })
  } catch (error) {
    if (signal?.aborted) return
    handlers.onError?.(error instanceof Error ? error : new Error('网络异常，无法连接 AI 服务'))
    return
  }

  if (response.status === 401) {
    const errJson = (await response.json().catch(() => null)) as { message?: unknown } | null
    const message =
      typeof errJson?.message === 'string' && errJson.message.trim()
        ? errJson.message
        : '登录状态已失效，请重新登录'
    handleUnauthorized()
    handlers.onError?.(new Error(message))
    return
  }
  if (!response.ok || !response.body) {
    const errJson = (await response.json().catch(() => null)) as { message?: unknown } | null
    const message =
      typeof errJson?.message === 'string' && errJson.message.trim()
        ? errJson.message
        : `AI 对话失败（HTTP ${response.status}）`
    if (response.status === 403 && message.includes('禁用')) {
      handleUnauthorized()
    }
    handlers.onError?.(new Error(message))
    return
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''
  let done = false
  let hasText = false

  try {
    while (!done) {
      const chunk = await reader.read()
      if (chunk.done) break
      buffer = (buffer + decoder.decode(chunk.value, { stream: true })).replace(/\r\n/g, '\n')
      const frames = buffer.split('\n\n')
      buffer = frames.pop() ?? ''
      for (const frame of frames) {
        const result = dispatchFrame(frame, handlers)
        if (result.hasText) hasText = true
        if (result.done) {
          done = true
          await reader.cancel().catch(() => undefined)
          break
        }
      }
    }
    if (!done) {
      const trailing = buffer + decoder.decode()
      if (trailing.trim()) {
        const result = dispatchFrame(trailing, handlers)
        if (result.hasText) hasText = true
        if (result.done) done = true
      }
    }
  } catch (error) {
    if (signal?.aborted) return
    handlers.onError?.(error instanceof Error ? error : new Error('AI 流式响应中断'))
    return
  } finally {
    reader.releaseLock()
  }

  if (signal?.aborted) return
  if (!done && !hasText) {
    handlers.onError?.(new Error('AI 响应中断，请稍后重试'))
    return
  }
  handlers.onDone?.()
}

/** 大模型生成整篇诊断报告通常需要 20-60 秒，单独放宽超时，避免被全局 15 秒中断 */
const DIAGNOSIS_TIMEOUT_MS = 180_000

export function diagnose(payload: DiagnosisPayload): Promise<DiagnosisReport> {
  return request<DiagnosisReport>({
    url: '/ai/diagnosis',
    method: 'post',
    data: payload,
    timeout: DIAGNOSIS_TIMEOUT_MS,
  })
}

export function latestDiagnosis(month: string): Promise<DiagnosisReport | null> {
  return request<DiagnosisReport | null>({ url: '/ai/diagnosis/latest', method: 'get', params: { month } })
}

export function suggestBudget(payload: BudgetSuggestionPayload): Promise<BudgetSuggestion> {
  return request<BudgetSuggestion>({
    url: '/ai/budget-suggestion',
    method: 'post',
    data: payload,
    timeout: DIAGNOSIS_TIMEOUT_MS,
  })
}

export function getAiConfig(): Promise<AiConfig> {
  return request<AiConfig>({ url: '/ai/config', method: 'get' })
}

export function saveAiConfig(payload: AiConfigSaveDTO): Promise<null> {
  return request<null>({ url: '/ai/config', method: 'put', data: payload })
}

export function useDefaultAiConfig(): Promise<null> {
  return request<null>({ url: '/ai/config/use-default', method: 'post' })
}

export function deleteAiConfig(): Promise<null> {
  return request<null>({ url: '/ai/config', method: 'delete' })
}

export function fetchAvailableModels(payload: FetchModelsDTO): Promise<string[]> {
  return request<string[]>({ url: '/ai/models', method: 'post', data: payload })
}

export function quickRecord(text: string): Promise<RecordItem> {
  return request<RecordItem>({ url: '/ai/quick-record', method: 'post', data: { text } })
}

export const aiApi = {
  chat,
  diagnose,
  latestDiagnosis,
  suggestBudget,
  quickRecord,
  getAiConfig,
  saveAiConfig,
  useDefaultAiConfig,
  deleteAiConfig,
  fetchAvailableModels,
  createConversationId,
}
