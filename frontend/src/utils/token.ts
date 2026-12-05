import type { UserRole } from '@/types'

const TOKEN_KEY = 'student_ledger_token'
const ROLE_KEY = 'student_ledger_role'

function storage(): Storage | null {
  try {
    return typeof localStorage === 'undefined' ? null : localStorage
  } catch {
    return null
  }
}

export function getToken(): string | null {
  return storage()?.getItem(TOKEN_KEY) ?? null
}

export function setToken(token: string): void {
  storage()?.setItem(TOKEN_KEY, token)
}

export function getRole(): UserRole | null {
  const role = storage()?.getItem(ROLE_KEY)
  if (role === '1') return 1
  if (role === '0') return 0
  return null
}

export function setRole(role: UserRole): void {
  storage()?.setItem(ROLE_KEY, String(role))
}

export function clearToken(): void {
  storage()?.removeItem(TOKEN_KEY)
  storage()?.removeItem(ROLE_KEY)
}
