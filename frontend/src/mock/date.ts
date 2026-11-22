/** 本地时间日期工具，避免 toISOString 的 UTC 偏移问题 */

export function pad2(value: number): string {
  return String(value).padStart(2, '0')
}

export function formatDate(date: Date): string {
  return `${date.getFullYear()}-${pad2(date.getMonth() + 1)}-${pad2(date.getDate())}`
}

export function formatDateTime(date: Date): string {
  return `${formatDate(date)} ${pad2(date.getHours())}:${pad2(date.getMinutes())}:${pad2(date.getSeconds())}`
}

export function today(): Date {
  const now = new Date()
  return new Date(now.getFullYear(), now.getMonth(), now.getDate())
}

export function todayStr(): string {
  return formatDate(today())
}

export function monthOf(date: Date): string {
  return `${date.getFullYear()}-${pad2(date.getMonth() + 1)}`
}

export function currentMonth(): string {
  return monthOf(new Date())
}

export function parseMonth(month: string): { year: number; monthIndex: number; totalDays: number } | null {
  const match = /^(\d{4})-(\d{2})$/.exec(month)
  if (!match) return null
  const year = Number(match[1])
  const monthNumber = Number(match[2])
  if (monthNumber < 1 || monthNumber > 12) return null
  return { year, monthIndex: monthNumber - 1, totalDays: daysInMonth(year, monthNumber - 1) }
}

export function daysInMonth(year: number, monthIndex: number): number {
  return new Date(year, monthIndex + 1, 0).getDate()
}

export function dateOf(year: number, monthIndex: number, day: number): Date {
  return new Date(year, monthIndex, day)
}

/** 按自然月偏移，返回 YYYY-MM */
export function shiftMonth(month: string, delta: number): string {
  const parsed = parseMonth(month)
  if (!parsed) return month
  const date = new Date(parsed.year, parsed.monthIndex + delta, 1)
  return monthOf(date)
}

/** 近 count 个月（含当前月），升序 */
export function lastMonths(count: number, from: Date = new Date()): string[] {
  const list: string[] = []
  for (let i = count - 1; i >= 0; i -= 1) {
    list.push(monthOf(new Date(from.getFullYear(), from.getMonth() - i, 1)))
  }
  return list
}

export function eachDayOfMonth(month: string): string[] {
  const parsed = parseMonth(month)
  if (!parsed) return []
  const list: string[] = []
  for (let day = 1; day <= parsed.totalDays; day += 1) {
    list.push(`${month}-${pad2(day)}`)
  }
  return list
}

export function isValidDateString(value: string): boolean {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value)
  if (!match) return false
  const year = Number(match[1])
  const monthIndex = Number(match[2]) - 1
  const day = Number(match[3])
  const date = new Date(year, monthIndex, day)
  return date.getFullYear() === year && date.getMonth() === monthIndex && date.getDate() === day
}

export function addDays(dateStr: string, delta: number): string {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(dateStr)
  if (!match) return dateStr
  const date = new Date(Number(match[1]), Number(match[2]) - 1, Number(match[3]) + delta)
  return formatDate(date)
}

/** 当前时间点之前某天的日期字符串 */
export function daysAgo(delta: number): string {
  const now = new Date()
  return addDays(formatDate(now), -delta)
}

export function round2(value: number): number {
  return Math.round((value + Number.EPSILON) * 100) / 100
}

export function percent(part: number, total: number): number {
  if (total <= 0) return 0
  return round2((part / total) * 100)
}
