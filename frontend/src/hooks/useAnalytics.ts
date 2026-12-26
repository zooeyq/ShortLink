import { onMounted, onUnmounted, ref } from 'vue'
import { getAnalyticsOverview, getLinkAnalytics, getVisitorInsights } from '../api/analytics'
import { getLinks } from '../api/links'
import { getErrorMessage, isUnauthorized } from '../api/request'
import type { AnalyticsOverview, LinkAnalytics } from '../types/analytics'
import type { ShortLink } from '../types/link'
import type { VisitorInsights } from '../types/visitor'

export type AnalyticsDays = 7 | 30 | 90

export function useAnalytics(onExpired: () => void) {
  const days = ref<AnalyticsDays>(7)
  const overview = ref<AnalyticsOverview | null>(null)
  const overviewLoading = ref(true)
  const overviewError = ref('')
  const links = ref<ShortLink[]>([])
  const linksLoading = ref(true)
  const linksError = ref('')
  const linkStats = ref<LinkAnalytics | null>(null)
  const linkLoading = ref(false)
  const linkError = ref('')
  const insights = ref<VisitorInsights | null>(null)
  const insightsLoading = ref(true)
  const insightsError = ref('')
  const session = new AbortController()
  let overviewLoadId = 0
  let linksLoadId = 0
  let linkLoadId = 0
  let insightsLoadId = 0

  function handleError(error: unknown, show: (message: string) => void) {
    if (session.signal.aborted) return
    if (isUnauthorized(error)) {
      session.abort()
      onExpired()
    } else {
      show(getErrorMessage(error))
    }
  }

  async function loadOverview() {
    const id = ++overviewLoadId
    overviewLoading.value = true
    overviewError.value = ''
    overview.value = null
    try {
      const data = await getAnalyticsOverview(days.value, session.signal)
      if (id !== overviewLoadId || session.signal.aborted) return
      overview.value = data
    } catch (error) {
      if (id === overviewLoadId) handleError(error, message => { overviewError.value = message })
    } finally {
      if (id === overviewLoadId) overviewLoading.value = false
    }
  }

  async function loadLinks() {
    const id = ++linksLoadId
    linksLoading.value = true
    linksError.value = ''
    try {
      const data = await getLinks(session.signal)
      if (id !== linksLoadId || session.signal.aborted) return
      links.value = data
    } catch (error) {
      if (id === linksLoadId) handleError(error, message => { linksError.value = message })
    } finally {
      if (id === linksLoadId) linksLoading.value = false
    }
  }

  async function loadLinkStats(id: number) {
    const loadId = ++linkLoadId
    linkLoading.value = true
    linkError.value = ''
    linkStats.value = null
    try {
      const data = await getLinkAnalytics(id, days.value, session.signal)
      if (loadId !== linkLoadId || session.signal.aborted) return
      linkStats.value = data
    } catch (error) {
      if (loadId === linkLoadId) handleError(error, message => { linkError.value = message })
    } finally {
      if (loadId === linkLoadId) linkLoading.value = false
    }
  }

  function clearLink() {
    linkLoadId += 1
    linkLoading.value = false
    linkError.value = ''
    linkStats.value = null
  }

  async function loadInsights(linkId: number | null) {
    const id = ++insightsLoadId
    insightsLoading.value = true
    insightsError.value = ''
    try {
      const data = await getVisitorInsights(days.value, linkId, session.signal)
      if (id !== insightsLoadId || session.signal.aborted) return
      insights.value = data
    } catch (error) {
      if (id === insightsLoadId) {
        insights.value = null
        handleError(error, message => { insightsError.value = message })
      }
    } finally {
      if (id === insightsLoadId) insightsLoading.value = false
    }
  }

  async function retryAll() {
    await Promise.all([loadOverview(), loadLinks()])
  }

  onMounted(() => {
    void loadOverview()
    void loadLinks()
  })

  onUnmounted(() => session.abort())

  return {
    days, overview, overviewLoading, overviewError,
    links, linksLoading, linksError,
    linkStats, linkLoading, linkError,
    insights, insightsLoading, insightsError,
    loadOverview, loadLinkStats, clearLink, loadLinks, retryAll,
    loadInsights,
  }
}
