/** API 常量与 Mock 开关 */
export const API_BASE_URL = '/api/v1'

/**
 * 默认关闭 Mock，请求经 Vite 代理转发到真实后端；
 * 需要无后端演示时在 .env.local 中设置 VITE_USE_MOCK=true。
 */
const mockFlag = import.meta.env.VITE_USE_MOCK
export const USE_MOCK = mockFlag === 'true'
