/**
 * 后端使用 `LocalDateTime` 序列化时间（例如 2026-05-14T22:10:00），
 * 这里统一解析成本地时间，并兼容带时区的 ISO 字符串。
 */
export function parseDateTime(value?: string | null): Date | null {
  if (!value) return null

  const normalized = value.trim()
  if (!normalized) return null

  const hasTimeZone = /(?:Z|[+-]\d{2}:?\d{2})$/i.test(normalized)
  const date = new Date(hasTimeZone ? normalized : normalized.replace(' ', 'T'))

  return Number.isNaN(date.getTime()) ? null : date
}

function pad(value: number): string {
  return value < 10 ? `0${value}` : String(value)
}

export function formatClock(date: Date | null): string {
  if (!date) return ''
  return `${pad(date.getHours())}:${pad(date.getMinutes())}`
}

export function formatDay(date: Date | null, now = new Date()): string {
  if (!date) return ''

  const startOfToday = new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime()
  const startOfTarget = new Date(date.getFullYear(), date.getMonth(), date.getDate()).getTime()
  const dayDiff = Math.round((startOfToday - startOfTarget) / 86_400_000)

  if (dayDiff <= 0) return formatClock(date)
  if (dayDiff === 1) return '昨天'
  if (dayDiff < 7) return `${dayDiff} 天前`

  return `${date.getFullYear()}/${date.getMonth() + 1}/${date.getDate()}`
}

/** 会话列表里的摘要时间，今天显示时分，更早显示日期。 */
export function formatListTime(value?: string | null): string {
  return formatDay(parseDateTime(value))
}

/** 消息分组之间的时间分隔文案。 */
export function formatSeparator(date: Date | null): string {
  if (!date) return ''

  const now = new Date()
  const startOfToday = new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime()
  const startOfTarget = new Date(date.getFullYear(), date.getMonth(), date.getDate()).getTime()
  const dayDiff = Math.round((startOfToday - startOfTarget) / 86_400_000)

  if (dayDiff <= 0) return formatClock(date)
  if (dayDiff === 1) return `昨天 ${formatClock(date)}`
  if (dayDiff < 7) return `${dayDiff} 天前 ${formatClock(date)}`

  return `${date.getFullYear()}/${date.getMonth() + 1}/${date.getDate()} ${formatClock(date)}`
}

/** 气泡上的悬停完整时间。 */
export function formatFullTime(value?: string | null): string {
  const date = parseDateTime(value)
  if (!date) return ''
  return `${date.getFullYear()}/${date.getMonth() + 1}/${date.getDate()} ${formatClock(date)}`
}
