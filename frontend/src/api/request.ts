import axios from 'axios'
import type { AxiosRequestConfig, AxiosResponse } from 'axios'
import type { Result } from '@/types'
import { ensureDemoSession, mockAdapter } from '@/mock'
import { clearToken, getToken } from '@/utils/token'
import { API_BASE_URL, USE_MOCK } from './config'

const consoleNotifier = (message: string, code: number): void => {
  console.error(`[API ${code}] ${message}`)
}

type ErrorNotifier = (message: string, code: number) => void
type UnauthorizedHandler = () => void

let errorNotifier: ErrorNotifier = consoleNotifier
let unauthorizedHandler: UnauthorizedHandler | null = null

/** 页面层可注入 Element Plus 的 ElMessage；默认仅打印到控制台 */
export function setErrorNotifier(notifier: ErrorNotifier | null): void {
  errorNotifier = notifier ?? consoleNotifier
}

/** 页面层可注入路由跳转；默认按契约跳转 /login */
export function setUnauthorizedHandler(handler: UnauthorizedHandler | null): void {
  unauthorizedHandler = handler
}

export function handleUnauthorized(): void {
  clearToken()
  if (unauthorizedHandler) {
    unauthorizedHandler()
    return
  }
  if (typeof window !== 'undefined' && window.location.pathname !== '/login') {
    window.location.assign('/login')
  }
}

export class ApiError extends Error {
  readonly code: number

  constructor(code: number, message: string) {
    super(message)
    this.name = 'ApiError'
    this.code = code
  }
}

const service = axios.create({
  baseURL: API_BASE_URL,
  timeout: 15000,
})

if (USE_MOCK) {
  service.defaults.adapter = mockAdapter
  ensureDemoSession()
}

service.interceptors.request.use((config) => {
  const token = getToken()
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

/**
 * 登录/注册请求本身就是未登录状态，它们的 401 是凭证错误，
 * 不能当作会话失效处理（否则错误密码会被改写成「登录状态已失效」）。
 */
const CREDENTIAL_URL = /\/auth\/(login|register)$/

service.interceptors.response.use(
  (response) => {
    const payload = response.data
    if (payload instanceof Blob) return response
    const result = payload as Result<unknown> | null
    if (result?.code === 200) return response

    const message = result?.message || '请求失败'
    if (result?.code === 401 && !CREDENTIAL_URL.test(response.config.url ?? '')) {
      handleUnauthorized()
    }
    errorNotifier(message, result?.code ?? 500)
    return Promise.reject(new ApiError(result?.code ?? 500, message))
  },
  (error: unknown) => {
    if (axios.isAxiosError<Result<unknown>>(error)) {
      if (error.response?.status === 401) {
        const body = error.response.data
        if (CREDENTIAL_URL.test(error.config?.url ?? '')) {
          const credentialMessage = body?.message || '用户名或密码错误'
          errorNotifier(credentialMessage, 401)
          return Promise.reject(new ApiError(401, credentialMessage))
        }
        handleUnauthorized()
        const unauthorizedMessage = body?.message || '登录状态已失效，请重新登录'
        errorNotifier(unauthorizedMessage, 401)
        return Promise.reject(new ApiError(401, unauthorizedMessage))
      }

      const result = error.response?.data
      if (result && typeof result.code === 'number') {
        if (result.code === 401) handleUnauthorized()
        errorNotifier(result.message || '请求失败', result.code)
        return Promise.reject(new ApiError(result.code, result.message || '请求失败'))
      }

      const message = error.code === 'ECONNABORTED' ? '请求超时，请稍后重试' : '网络异常，请确认后端服务已启动'
      const code = error.response?.status ?? 0
      errorNotifier(message, code)
      return Promise.reject(new ApiError(code, message))
    }

    errorNotifier('请求失败，请稍后重试', 0)
    return Promise.reject(new ApiError(0, '请求失败，请稍后重试'))
  },
)

/** 发起请求并直接返回 Result.data */
export async function request<T>(config: AxiosRequestConfig): Promise<T> {
  const response = await service.request<Result<T>>(config)
  return response.data.data
}

function headerValue(headers: AxiosResponse<Blob>['headers'], name: string): string | null {
  const matchedKey = Object.keys(headers).find((key) => key.toLowerCase() === name)
  const value = matchedKey ? headers[matchedKey] : undefined
  if (typeof value === 'string') return value
  if (Array.isArray(value)) return value[0] ?? null
  return null
}

function filenameFromHeaders(response: AxiosResponse<Blob>): string | null {
  const disposition = headerValue(response.headers, 'content-disposition')
  if (!disposition) return null
  const match = /filename="?([^";]+)"?/i.exec(disposition)
  return match?.[1] ?? null
}

/** 下载类接口：返回二进制内容与后端声明的文件名 */
export async function requestBlob(
  config: AxiosRequestConfig,
): Promise<{ blob: Blob; filename: string | null }> {
  const response = await service.request<Blob>({ ...config, responseType: 'blob' })
  return { blob: response.data, filename: filenameFromHeaders(response) }
}
