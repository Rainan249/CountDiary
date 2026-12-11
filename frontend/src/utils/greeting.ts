/**
 * 按本地小时返回分时段问候语，凌晨使用晚安提醒。
 */
export function greetingForHour(hour: number, name: string): string {
  if (hour >= 5 && hour < 11) return `Hi，${name}，早上好！`
  if (hour >= 11 && hour < 14) return `Hi，${name}，中午好！`
  if (hour >= 14 && hour < 18) return `Hi，${name}，下午好！`
  if (hour >= 18 && hour < 23) return `Hi，${name}，晚上好！`
  return `晚安，${name}，早点睡！`
}
