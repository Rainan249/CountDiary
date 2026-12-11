import { ref } from 'vue'

export type ThemeMode = 'light' | 'dark'

const THEME_STORAGE_KEY = 'countdiary:theme:v1'

export const themeMode = ref<ThemeMode>('light')
export const isDark = ref(false)

function applyTheme(mode: ThemeMode): void {
  themeMode.value = mode
  isDark.value = mode === 'dark'
  if (typeof document === 'undefined') return
  const root = document.documentElement
  root.setAttribute('data-theme', mode)
  root.classList.toggle('dark', mode === 'dark')
}

export function initTheme(): void {
  let saved: string | null = null
  try {
    saved = typeof localStorage === 'undefined' ? null : localStorage.getItem(THEME_STORAGE_KEY)
  } catch {
    saved = null
  }
  const initial: ThemeMode = saved === 'dark' ? 'dark' : 'light'
  applyTheme(initial)
}

export function setTheme(mode: ThemeMode): void {
  applyTheme(mode)
  try {
    localStorage.setItem(THEME_STORAGE_KEY, mode)
  } catch {
    // ignore storage errors in private mode
  }
}

export function toggleTheme(): void {
  setTheme(isDark.value ? 'light' : 'dark')
}
