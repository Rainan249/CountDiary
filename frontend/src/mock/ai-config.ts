import type { AdminDefaultAiConfig, AiConfig } from '@/types'
import { getDb } from './db'
import { asBody, asString, failure, success } from './http'
import type { MockRequest, MockResponse } from './http'

interface StoredAiConfig {
  useDefault?: boolean
  baseUrl: string
  apiKey: string
  modelName: string
}

interface StoredAdminDefaultAiConfig extends StoredAiConfig {
  enabled: boolean
}

const STORAGE_KEY = 'student_ledger:ai-config:v1'
const ADMIN_DEFAULT_STORAGE_KEY = 'student_ledger:admin-ai-default:v1'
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

function readAdminDefault(): StoredAdminDefaultAiConfig {
  const raw = storage()?.getItem(ADMIN_DEFAULT_STORAGE_KEY)
  if (!raw) return { enabled: false, baseUrl: '', apiKey: '', modelName: '' }
  try {
    const parsed = JSON.parse(raw) as Partial<StoredAdminDefaultAiConfig> | null
    return {
      enabled: Boolean(parsed?.enabled),
      baseUrl: typeof parsed?.baseUrl === 'string' ? parsed.baseUrl : '',
      apiKey: typeof parsed?.apiKey === 'string' ? parsed.apiKey : '',
      modelName: typeof parsed?.modelName === 'string' ? parsed.modelName : '',
    }
  } catch {
    return { enabled: false, baseUrl: '', apiKey: '', modelName: '' }
  }
}

function writeAdminDefault(config: StoredAdminDefaultAiConfig): void {
  try {
    storage()?.setItem(ADMIN_DEFAULT_STORAGE_KEY, JSON.stringify(config))
  } catch {
    // ignore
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

function resolveAdminDefaultApiKey(input: string): string | null {
  const stored = readAdminDefault()
  if (input.includes('****')) return stored.apiKey || null
  return input || null
}

function requireAdmin(userId: number): MockResponse | null {
  const user = getDb().users.find((item) => item.id === userId)
  if (!user) return failure('用户不存在', 401)
  if (user.status === 0) return failure('该账号已被管理员禁用', 403)
  if (user.role !== 1) return failure('仅管理员可访问该功能', 403)
  return null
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
  return ['gpt-4o-mini', 'deepseek-chat', 'qwen-plus']
}

export function getAiConfig(request: MockRequest): MockResponse {
  const stored = readStore()[String(request.userId)]
  const adminDef = readAdminDefault()
  const defaultAvailable = Boolean(adminDef.enabled && adminDef.baseUrl && adminDef.apiKey)

  if (stored?.useDefault) {
    if (defaultAvailable) {
      const config: AiConfig = {
        baseUrl: '',
        apiKey: '',
        hasApiKey: true,
        modelName: '系统默认',
        usingDefault: true,
        defaultAvailable: true,
        defaultModelName: '',
      }
      return success(config)
    }
    const config: AiConfig = {
      baseUrl: DEFAULT_BASE_URL,
      apiKey: '',
      hasApiKey: false,
      modelName: DEFAULT_MODEL,
      usingDefault: false,
      defaultAvailable: false,
      defaultModelName: '',
    }
    return success(config)
  }

  if (stored?.apiKey) {
    const config: AiConfig = {
      baseUrl: stored.baseUrl,
      apiKey: maskKey(stored.apiKey),
      hasApiKey: true,
      modelName: stored.modelName,
      usingDefault: false,
      defaultAvailable,
      defaultModelName: '',
    }
    return success(config)
  }

  const config: AiConfig = {
    baseUrl: DEFAULT_BASE_URL,
    apiKey: '',
    hasApiKey: false,
    modelName: DEFAULT_MODEL,
    usingDefault: false,
    defaultAvailable,
    defaultModelName: '',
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
  store[String(request.userId)] = { useDefault: false, baseUrl, apiKey: resolvedKey, modelName }
  writeStore(store)
  return success(null)
}

export function useDefaultAiConfig(request: MockRequest): MockResponse {
  const adminDef = readAdminDefault()
  const defaultAvailable = Boolean(adminDef.enabled && adminDef.baseUrl && adminDef.apiKey)
  if (!defaultAvailable) {
    return failure('管理员暂未开启全站默认 AI')
  }
  const store = readStore()
  store[String(request.userId)] = { useDefault: true, baseUrl: '', apiKey: '', modelName: '' }
  writeStore(store)
  return success(null)
}

export function deleteAiConfig(request: MockRequest): MockResponse {
  const store = readStore()
  delete store[String(request.userId)]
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

export function getAdminDefaultAiConfig(request: MockRequest): MockResponse {
  const denied = requireAdmin(request.userId)
  if (denied) return denied

  const stored = readAdminDefault()
  const hasApiKey = Boolean(stored.apiKey)
  const config: AdminDefaultAiConfig = {
    enabled: stored.enabled,
    baseUrl: stored.baseUrl,
    apiKey: hasApiKey ? maskKey(stored.apiKey) : '',
    hasApiKey,
    modelName: stored.modelName,
  }
  return success(config)
}

export function saveAdminDefaultAiConfig(request: MockRequest): MockResponse {
  const denied = requireAdmin(request.userId)
  if (denied) return denied

  const body = asBody(request.body)
  const enabled = Boolean(body.enabled)
  const baseUrl = asString(body.baseUrl).trim()
  const apiKey = asString(body.apiKey).trim()
  const modelName = asString(body.modelName).trim()

  if (baseUrl && !isValidHttpUrl(baseUrl)) return failure('请输入合法的 API 地址')
  if (enabled && (!baseUrl || !modelName || !apiKey)) {
    return failure('启用全站默认 AI 时请完整填写地址、密钥与模型名称')
  }

  let resolvedKey = ''
  if (enabled || apiKey) {
    resolvedKey = resolveAdminDefaultApiKey(apiKey) ?? ''
    if (!resolvedKey) return failure('请填写有效的 API Key')
  }

  writeAdminDefault({ enabled, baseUrl, apiKey: resolvedKey, modelName })
  return success(null)
}

export function fetchAdminDefaultModels(request: MockRequest): MockResponse {
  const denied = requireAdmin(request.userId)
  if (denied) return denied

  const body = asBody(request.body)
  const baseUrl = asString(body.baseUrl).trim()
  const apiKey = asString(body.apiKey).trim()

  if (!baseUrl || !isValidHttpUrl(baseUrl)) return failure('请输入合法的 API 地址')
  if (!apiKey) return failure('请先填写 API Key')

  const resolvedKey = resolveAdminDefaultApiKey(apiKey)
  if (!resolvedKey) return failure('已保存的 API Key 不存在，请重新填写')

  return success(modelsFor(baseUrl).sort((a, b) => a.localeCompare(b)))
}
