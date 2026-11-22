/** API 常量与 Mock 开关 */
export const API_BASE_URL = '/api/v1'

/**
 * 默认开启 Mock，无需后端即可完整读写；
 * 联调真实后端时在 .env 中设置 VITE_USE_MOCK=false。
 */
const mockFlag = import.meta.env.VITE_USE_MOCK
export const USE_MOCK = mockFlag === undefined || mockFlag === '' ? true : mockFlag === 'true'
