export interface BreakdownItem {
  label: string
  clicks: number
}

export interface RecentVisit {
  linkId: number
  shortCode: string
  shortUrl: string
  originalUrl: string
  referrer: string | null
  device: string | null
  browser: string | null
  os: string | null
  source: string | null
  accessedAt: string
}

/** GET /api/analytics/insights?days=&linkId= */
export interface VisitorInsights {
  clicksInRange: number
  uniqueVisitors: number
  browsers: BreakdownItem[]
  operatingSystems: BreakdownItem[]
  devices: BreakdownItem[]
  sources: BreakdownItem[]
  recentVisits: RecentVisit[]
}
