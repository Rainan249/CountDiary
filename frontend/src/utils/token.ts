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
  return role === 'ADMIN' || role === 'USER' ? role : null
}

export function setRole(role: UserRole): void {
  storage()?.setItem(ROLE_KEY, role)
}

export function clearToken(): void {
  storage()?.removeItem(TOKEN_KEY)
  storage()?.removeItem(ROLE_KEY)
}
