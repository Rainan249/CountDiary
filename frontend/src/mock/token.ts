function encodeBase64(value: string): string {
  return typeof btoa === 'function' ? btoa(value) : value
}

function decodeBase64(value: string): string {
  return typeof atob === 'function' ? atob(value) : value
}

/** 生成形如 JWT 的 mock token，仅用于本地演示 */
export function createMockToken(userId: number): string {
  const payload = encodeBase64(JSON.stringify({ sub: userId, iat: Date.now() }))
  return `mock.${payload}.local`
}

export function parseMockToken(token: string | null | undefined): number | null {
  if (!token) return null
  const parts = token.split('.')
  const payload = parts[1]
  if (parts.length !== 3 || !payload) return null
  try {
    const parsed = JSON.parse(decodeBase64(payload)) as { sub?: unknown }
    return typeof parsed.sub === 'number' ? parsed.sub : null
  } catch {
    return null
  }
}
