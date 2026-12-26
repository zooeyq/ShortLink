/** 一天的访问汇总；date 为服务器本地日期 yyyy-MM-dd。 */
export interface DailyClicks {
  date: string
  clicks: number
}

export interface AnalyticsOverview {
  totalLinks: number
  activeLinks: number
  totalClicks: number
  clicksInRange: number
  daily: DailyClicks[]
}

export interface LinkAnalytics {
  linkId: number
  totalClicks: number
  clicksInRange: number
  daily: DailyClicks[]
}
