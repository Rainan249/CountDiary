import type { AiConfig } from '@/types'
import { asBody, asString, failure, success } from './http'
import type { MockRequest, MockResponse } from './http'

interface StoredAiConfig {
  baseUrl: string
  apiKey: string
  modelName: string
}

const STORAGE_KEY = 'student_ledger:ai-config:v1'
const DEFAULT_BASE_URL = 'https://api.deepseek.com/v1'
const DEFAULT_MODEL = 'deepseek-chat'

function storage(): Storage | null {
  try {
    return typeof localStorage === 'undefined' ? null : localStorage
  } catch {
    return null
  }
}

function readStore(): Record<string, StoredAiConfig> {
  const raw = storage()?.getItem(STORAGE_KEY)
  if (!raw) return {}
  try {
    const parsed = JSON.parse(raw) as unknown
    return typeof parsed === 'object' && parsed !== null
      ? (parsed as Record<string, StoredAiConfig>)
      : {}
  } catch {
    return {}
  }
}

function writeStore(store: Record<string, StoredAiConfig>): void {
  try {
    storage()?.setItem(STORAGE_KEY, JSON.stringify(store))
  } catch {
    // 隐私模式 / 配额不足时仅保留单次会话可用的配置
  }
}

function maskKey(key: string): string {
  if (!key) return ''
  if (key.length <= 8) return '****'
  return `${key.slice(0, 3)}****${key.slice(-4)}`
}

function resolveApiKey(userId: number, input: string): string | null {
  const stored = readStore()[String(userId)]
  if (input.includes('****')) return stored?.apiKey ?? null
  return input || null
}

function isValidHttpUrl(value: string): boolean {
  try {
    const url = new URL(value)
    return url.protocol === 'http:' || url.protocol === 'https:'
  } catch {
    return false
  }
}

function modelsFor(baseUrl: string): string[] {
  const host = baseUrl.toLowerCase()
  if (host.includes('magpie.icgy.me')) {
    return ['gpt-4o-mini', 'deepseek-chat', 'claude-3.5-sonnet']
  }
  if (host.includes('deepseek')) {
    return ['deepseek-chat', 'deepseek-reasoner']
  }
  if (host.includes('openrouter')) {
    return [
      'anthropic/claude-3.5-sonnet',
      'deepseek/deepseek-chat',
      'google/gemini-2.0-flash-001',
      'meta-llama/llama-3.3-70b-instruct',
      'openai/gpt-4o',
      'openai/gpt-4o-mini',
    ]
  }
  if (host.includes('openai')) {
    return ['gpt-4.1', 'gpt-4.1-mini', 'gpt-4o', 'gpt-4o-mini', 'o3-mini']
  }
  return ['deepseek-chat', 'gpt-4o-mini', 'qwen-plus']
}

export function getAiConfig(request: MockRequest): MockResponse {
  const stored = readStore()[String(request.userId)]
  const hasApiKey = Boolean(stored?.apiKey)
  const config: AiConfig = {
    baseUrl: stored?.baseUrl ?? DEFAULT_BASE_URL,
    apiKey: hasApiKey ? maskKey(stored?.apiKey ?? '') : '',
    hasApiKey,
    modelName: stored?.modelName ?? DEFAULT_MODEL,
  }
  return success(config)
}

export function saveAiConfig(request: MockRequest): MockResponse {
  const body = asBody(request.body)
  const baseUrl = asString(body.baseUrl).trim()
  const apiKey = asString(body.apiKey).trim()
  const modelName = asString(body.modelName).trim()

  if (!baseUrl || !isValidHttpUrl(baseUrl)) return failure('请输入合法的 API 地址')
  if (!modelName) return failure('请选择或输入模型名称')
  if (!apiKey) return failure('请输入 API Key')

  const resolvedKey = resolveApiKey(request.userId, apiKey)
  if (!resolvedKey) return failure('已保存的 API Key 不存在，请重新填写')

  const store = readStore()
  store[String(request.userId)] = { baseUrl, apiKey: resolvedKey, modelName }
  writeStore(store)
  return success(null)
}

export function fetchModels(request: MockRequest): MockResponse {
  const body = asBody(request.body)
  const baseUrl = asString(body.baseUrl).trim()
  const apiKey = asString(body.apiKey).trim()

  if (!baseUrl || !isValidHttpUrl(baseUrl)) return failure('请输入合法的 API 地址')
  if (!apiKey) return failure('请先填写 API Key')

  const resolvedKey = resolveApiKey(request.userId, apiKey)
  if (!resolvedKey) return failure('已保存的 API Key 不存在，请重新填写')

  return success(modelsFor(baseUrl).sort((a, b) => a.localeCompare(b)))
}
