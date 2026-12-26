import type { LinkStatus, ShortLink } from '../types/link'

const countFormatter = new Intl.NumberFormat('zh-CN')

/** 服务器返回的是不带时区的本地时间。 */
export function parseLocalDateTime(value: string): Date | null {
  const parsed = new Date(value.replace(' ', 'T'))
  return Number.isNaN(parsed.getTime()) ? null : parsed
}

function pad(value: number): string {
  return String(value).padStart(2, '0')
}

export function formatDateTime(value: string | null | undefined): string {
  if (!value) return '—'
  const date = parseLocalDateTime(value)
  if (!date) return value
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
}

export function formatDate(value: string): string {
  const date = parseLocalDateTime(value)
  if (!date) return value
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

export function formatRelativeTime(value: string | null, now: number): string {
  if (!value) return '暂无访问'
  const date = parseLocalDateTime(value)
  if (!date) return value
  const diff = Math.max(0, now - date.getTime())
  const minute = 60_000
  const hour = 60 * minute
  const day = 24 * hour
  if (diff < minute) return '刚刚'
  if (diff < hour) return `${Math.floor(diff / minute)} 分钟前`
  if (diff < day) return `${Math.floor(diff / hour)} 小时前`
  if (diff < 2 * day) return '昨天'
  return formatDateTime(value)
}

export function getLinkStatus(link: Pick<ShortLink, 'enabled' | 'expiresAt'>, now: number): LinkStatus {
  if (!link.enabled) return 'inactive'
  if (link.expiresAt) {
    const expiry = parseLocalDateTime(link.expiresAt)
    if (expiry && expiry.getTime() <= now) return 'expired'
  }
  return 'active'
}

export const statusLabels: Record<LinkStatus, string> = {
  active: '启用中',
  inactive: '已停用',
  expired: '已过期',
}

export function formatCount(value: number): string {
  return countFormatter.format(value)
}

export function toLocalApiDateTime(value: string): string {
  // datetime-local 没有时区；保留用户看到的本地时间，避免 toISOString 转成 UTC。
  return value.slice(0, 16).replace('T', ' ') + ':00'
}

export function isToday(date: string, now: number): boolean {
  const current = new Date(now)
  return date === `${current.getFullYear()}-${pad(current.getMonth() + 1)}-${pad(current.getDate())}`
}
