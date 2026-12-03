export function pad2(value: number): string {
  return String(value).padStart(2, '0')
}

export function formatDate(date: Date): string {
  return `${date.getFullYear()}-${pad2(date.getMonth() + 1)}-${pad2(date.getDate())}`
}

export function todayStr(): string {
  return formatDate(new Date())
}

export function currentMonth(): string {
  const now = new Date()
  return `${now.getFullYear()}-${pad2(now.getMonth() + 1)}`
}

/** 自然周：周一至周日 */
export function weekRange(reference = new Date()): { startDate: string; endDate: string } {
  const base = new Date(reference.getFullYear(), reference.getMonth(), reference.getDate())
  const offset = (base.getDay() + 6) % 7
  const start = new Date(base.getFullYear(), base.getMonth(), base.getDate() - offset)
  const end = new Date(start.getFullYear(), start.getMonth(), start.getDate() + 6)
  return { startDate: formatDate(start), endDate: formatDate(end) }
}

/** 当前自然年：1 月 1 日至 12 月 31 日 */
export function yearRange(reference = new Date()): { startDate: string; endDate: string } {
  const year = reference.getFullYear()
  return { startDate: `${year}-01-01`, endDate: `${year}-12-31` }
}

export function monthRange(month: string): { startDate: string; endDate: string } {
  const [yearRaw, monthRaw] = month.split('-')
  const year = Number(yearRaw)
  const monthNumber = Number(monthRaw)
  if (!Number.isFinite(year) || !Number.isFinite(monthNumber)) {
    const today = todayStr()
    return { startDate: today, endDate: today }
  }
  const totalDays = new Date(year, monthNumber, 0).getDate()
  return { startDate: `${month}-01`, endDate: `${month}-${pad2(totalDays)}` }
}

export function monthLabel(month: string): string {
  const [year, monthNumber] = month.split('-')
  return `${year} 年 ${Number(monthNumber)} 月`
}

/** 按 YYYY-MM 平移月份，自动处理跨年 */
export function shiftMonth(month: string, delta: number): string {
  const [yearRaw, monthRaw] = month.split('-')
  const year = Number(yearRaw)
  const monthNumber = Number(monthRaw)
  if (!Number.isFinite(year) || !Number.isFinite(monthNumber)) return month
  const date = new Date(year, monthNumber - 1 + delta, 1)
  return `${date.getFullYear()}-${pad2(date.getMonth() + 1)}`
}

export function shortDate(date: string): string {
  return date.slice(5)
}

export function monthStartWeekday(month: string): number {
  const [yearRaw, monthRaw] = month.split('-')
  const date = new Date(Number(yearRaw), Number(monthRaw) - 1, 1)
  return (date.getDay() + 6) % 7
}
