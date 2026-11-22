export function pad2(value: number): string {
  return String(value).padStart(2, '0')
}

export function todayStr(): string {
  const now = new Date()
  return `${now.getFullYear()}-${pad2(now.getMonth() + 1)}-${pad2(now.getDate())}`
}

export function currentMonth(): string {
  const now = new Date()
  return `${now.getFullYear()}-${pad2(now.getMonth() + 1)}`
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

export function shortDate(date: string): string {
  return date.slice(5)
}

export function monthStartWeekday(month: string): number {
  const [yearRaw, monthRaw] = month.split('-')
  const date = new Date(Number(yearRaw), Number(monthRaw) - 1, 1)
  return (date.getDay() + 6) % 7
}
