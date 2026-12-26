import type { AnalyticsOverview, DailyClicks, LinkAnalytics } from '../types/analytics'
import type { BreakdownItem, RecentVisit, VisitorInsights } from '../types/visitor'
import { isRecord, request } from './request'

function isNonNegativeInteger(value: unknown): value is number {
  return typeof value === 'number' && Number.isSafeInteger(value) && value >= 0
}

function parseDaily(value: unknown): DailyClicks[] {
  if (!Array.isArray(value)) throw new Error('访问趋势数据格式不正确')
  return value.map((row) => {
    if (
      !isRecord(row) || typeof row.date !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(row.date) ||
      !isNonNegativeInteger(row.clicks)
    ) {
      throw new Error('访问趋势数据格式不正确')
    }
    return { date: row.date, clicks: row.clicks }
  })
}

/** GET /api/analytics/overview */
export async function getAnalyticsOverview(days: number, signal?: AbortSignal): Promise<AnalyticsOverview> {
  const data = await request.get(`/analytics/overview?days=${days}`, signal)
  if (!isRecord(data)) throw new Error('访问汇总数据格式不正确')
  const { totalLinks, activeLinks, totalClicks, clicksInRange } = data
  if (
    !isNonNegativeInteger(totalLinks) || !isNonNegativeInteger(activeLinks) ||
    !isNonNegativeInteger(totalClicks) || !isNonNegativeInteger(clicksInRange)
  ) {
    throw new Error('访问汇总数据格式不正确')
  }
  return { totalLinks, activeLinks, totalClicks, clicksInRange, daily: parseDaily(data.daily) }
}

/** GET /api/analytics/links/{id} */
export async function getLinkAnalytics(id: number, days: number, signal?: AbortSignal): Promise<LinkAnalytics> {
  const data = await request.get(`/analytics/links/${id}?days=${days}`, signal)
  if (
    !isRecord(data) || data.linkId !== id || !isNonNegativeInteger(data.totalClicks) ||
    !isNonNegativeInteger(data.clicksInRange)
  ) {
    throw new Error('单条链接的访问数据格式不正确')
  }
  return {
    linkId: data.linkId,
    totalClicks: data.totalClicks,
    clicksInRange: data.clicksInRange,
    daily: parseDaily(data.daily),
  }
}

function parseBreakdown(value: unknown, name: string): BreakdownItem[] {
  if (!Array.isArray(value)) throw new Error(`${name}数据格式不正确`)
  return value.map((row) => {
    if (!isRecord(row) || typeof row.label !== 'string' || !isNonNegativeInteger(row.clicks)) {
      throw new Error(`${name}数据格式不正确`)
    }
    return { label: row.label, clicks: row.clicks }
  })
}

function nullableText(value: unknown): string | null {
  if (value === null || value === undefined) return null
  if (typeof value !== 'string') throw new Error('访问画像数据格式不正确')
  return value
}

function parseVisits(value: unknown): RecentVisit[] {
  if (!Array.isArray(value)) throw new Error('最近访问数据格式不正确')
  return value.map((row) => {
    if (
      !isRecord(row) || typeof row.linkId !== 'number' || !Number.isSafeInteger(row.linkId) ||
      typeof row.shortCode !== 'string' || typeof row.shortUrl !== 'string' ||
      typeof row.originalUrl !== 'string' || typeof row.accessedAt !== 'string'
    ) {
      throw new Error('最近访问数据格式不正确')
    }
    return {
      linkId: row.linkId,
      shortCode: row.shortCode,
      shortUrl: row.shortUrl,
      originalUrl: row.originalUrl,
      referrer: nullableText(row.referrer),
      device: nullableText(row.device),
      browser: nullableText(row.browser),
      os: nullableText(row.os),
      source: nullableText(row.source),
      accessedAt: row.accessedAt,
    }
  })
}

/** GET /api/analytics/insights；linkId 为 null 时查看全部链接。 */
export async function getVisitorInsights(
  days: number, linkId: number | null, signal?: AbortSignal,
): Promise<VisitorInsights> {
  const query = linkId === null ? `days=${days}` : `days=${days}&linkId=${linkId}`
  const data = await request.get(`/analytics/insights?${query}`, signal)
  if (!isRecord(data)) throw new Error('访问画像数据格式不正确')
  if (!isNonNegativeInteger(data.clicksInRange) || !isNonNegativeInteger(data.uniqueVisitors)) {
    throw new Error('访问画像数据格式不正确')
  }
  return {
    clicksInRange: data.clicksInRange,
    uniqueVisitors: data.uniqueVisitors,
    browsers: parseBreakdown(data.browsers, '浏览器分布'),
    operatingSystems: parseBreakdown(data.operatingSystems, '操作系统分布'),
    devices: parseBreakdown(data.devices, '设备分布'),
    sources: parseBreakdown(data.sources, '来源分布'),
    recentVisits: parseVisits(data.recentVisits),
  }
}
