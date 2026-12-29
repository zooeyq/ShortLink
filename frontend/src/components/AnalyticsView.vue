<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { useAnalytics, type AnalyticsDays } from '../hooks/useAnalytics'
import type { ShortLink } from '../types/link'
import {
  formatCount, formatDate, getLinkStatus, parseLocalDateTime, statusLabels,
} from '../utils/link-format'
import DailyChart from './DailyChart.vue'
import Icon from './Icon.vue'
import VisitorPanel from './VisitorPanel.vue'

const props = defineProps<{ selectedLinkId: number | null }>()
const emit = defineEmits<{ selectLink: [id: number | null]; goLinks: []; expired: [] }>()

const {
  days, overview, overviewLoading, overviewError,
  links, linksLoading, linksError,
  linkStats, linkLoading, linkError,
  insights, insightsLoading, insightsError,
  loadOverview, loadLinkStats, clearLink, loadLinks, retryAll,
  loadInsights,
} = useAnalytics(() => emit('expired'))

const insightRef = ref<HTMLElement | null>(null)
const viewNow = Date.now()
let hasMounted = false

const rangeOptions: { value: AnalyticsDays; label: string }[] = [
  { value: 7, label: '近 7 天' },
  { value: 30, label: '近 30 天' },
  { value: 90, label: '近 90 天' },
]

const rankedLinks = computed(() => [...links.value].sort((a, b) => {
  if (b.clickCount !== a.clickCount) return b.clickCount - a.clickCount
  const aTime = parseLocalDateTime(a.createdAt)?.getTime() ?? 0
  const bTime = parseLocalDateTime(b.createdAt)?.getTime() ?? 0
  return bTime - aTime
}))

const selectedLink = computed(() => links.value.find(link => link.id === props.selectedLinkId) ?? null)

const unavailableLinks = computed(() => {
  const data = overview.value
  if (!data) return 0
  return Math.max(0, data.totalLinks - data.activeLinks)
})

const emptyTrend = computed(() => {
  const data = overview.value
  if (!data || data.clicksInRange > 0) return { title: '', message: '', action: '' }
  const title = `近 ${days.value} 天还没有点击`
  if (data.totalClicks === 0) {
    return { title, message: '分享短链接，有人打开后，每天的点击趋势会显示在这里。', action: '去分享短链接' }
  }
  return {
    title,
    message: `累计已有 ${formatCount(data.totalClicks)} 次点击，可以切换更长的时间范围查看。`,
    action: '',
  }
})

const emptyLinkTrend = computed(() => {
  const stats = linkStats.value
  if (!stats || stats.clicksInRange > 0) return { title: '', message: '' }
  const title = `近 ${days.value} 天还没有点击`
  if (stats.totalClicks === 0) return { title: '这条短链接还没有点击', message: '把链接分享出去，新的点击会显示在这里。' }
  return {
    title,
    message: `累计已有 ${formatCount(stats.totalClicks)} 次点击，可以切换更长的时间范围查看。`,
  }
})

function setDays(value: AnalyticsDays) {
  if (days.value !== value) days.value = value
}

function displayShortUrl(link: ShortLink) {
  try {
    const parsed = new URL(link.shortUrl)
    return parsed.host + parsed.pathname
  } catch {
    return link.shortUrl
  }
}

function displayOriginalUrl(link: ShortLink) {
  return link.originalUrl.replace(/^https?:\/\//i, '')
}

function setSelectedLink(id: number | null) {
  emit('selectLink', id)
}

function toggleLinkDetail(id: number) {
  emit('selectLink', props.selectedLinkId === id ? null : id)
}

async function retrySelectedLink() {
  if (props.selectedLinkId !== null) await loadLinkStats(props.selectedLinkId)
}

watch(days, () => {
  void loadOverview()
  if (props.selectedLinkId !== null) void loadLinkStats(props.selectedLinkId)
})

watch(() => props.selectedLinkId, async (id) => {
  if (id === null) {
    clearLink()
    return
  }
  void loadLinkStats(id)
  if (hasMounted) {
    await nextTick()
    const reduce = window.matchMedia('(prefers-reduced-motion: reduce)').matches
    insightRef.value?.scrollIntoView({ block: 'nearest', behavior: reduce ? 'auto' : 'smooth' })
  }
}, { immediate: true })

watch([days, () => props.selectedLinkId], () => {
  void loadInsights(props.selectedLinkId)
}, { immediate: true })

onMounted(() => { hasMounted = true })
</script>

<template>
  <div class="analytics-page">
    <header class="analytics-heading">
      <div class="heading-copy">
        <h1>访问分析</h1>
        <p>按时间查看点击趋势，找出最常被打开的链接。</p>
      </div>
      <div class="range-picker">
        <span id="range-label" class="range-label">统计范围</span>
        <div class="range-segments" role="group" aria-labelledby="range-label">
          <button
            v-for="option in rangeOptions"
            :key="option.value"
            type="button"
            :class="{ active: days === option.value }"
            :aria-pressed="days === option.value"
            @click="setDays(option.value)"
          >{{ option.label }}</button>
        </div>
      </div>
    </header>

    <div v-if="overviewLoading" class="analytics-loading" role="status" aria-label="正在加载访问分析">
      <span class="sr-only">正在加载访问分析…</span>
      <div class="ledger-skeleton" aria-hidden="true">
        <div v-for="index in 2" :key="index" class="ledger-skeleton-card">
          <span class="skeleton skeleton-line skeleton-kpi-label"></span>
          <span class="skeleton skeleton-line skeleton-kpi-value"></span>
          <span class="skeleton skeleton-line skeleton-kpi-note"></span>
        </div>
      </div>
      <div class="chart-skeleton" aria-hidden="true">
        <div class="chart-skeleton-head">
          <span class="skeleton skeleton-line skeleton-kpi-label"></span>
          <span class="skeleton skeleton-line skeleton-kpi-value"></span>
        </div>
        <div class="chart-skeleton-bars">
          <span v-for="index in 14" :key="index" class="skeleton" :style="{ height: `${18 + ((index * 23) % 68)}%` }"></span>
        </div>
      </div>
    </div>

    <div v-else-if="overviewError" class="list-state analytics-error" role="alert">
      <div class="state-icon state-icon-error"><Icon name="alert" :size="28" /></div>
      <h3>访问分析暂时没有加载出来</h3>
      <p>{{ overviewError }}</p>
      <button class="secondary-button" type="button" @click="retryAll">
        <Icon name="refresh" :size="17" />
        重新加载
      </button>
    </div>

    <div v-else-if="overview && overview.totalLinks === 0" class="list-state analytics-empty">
      <div class="state-icon"><Icon name="analytics" :size="28" /></div>
      <h3>还没有可以分析的链接</h3>
      <p>先创建第一条短链接。有人访问后，点击趋势和单条表现会出现在这里。</p>
      <button class="secondary-button" type="button" @click="emit('goLinks')">
        去创建短链接
        <Icon name="arrow" :size="17" />
      </button>
    </div>

    <template v-else-if="overview">
      <dl class="ledger" aria-label="访问概览">
        <div class="ledger-group ledger-clicks">
          <div class="ledger-head">
            <dt class="ledger-title">点击数据</dt>
            <span class="ledger-range-tag">近 {{ days }} 天</span>
          </div>
          <dd class="ledger-primary">
            <span class="ledger-value">{{ formatCount(overview.clicksInRange) }}</span>
            <span class="ledger-unit">次区间点击</span>
          </dd>
          <dd class="ledger-meta">
            <span>全部时间累计 {{ formatCount(overview.totalClicks) }} 次</span>
          </dd>
        </div>
        <div class="ledger-group ledger-links">
          <div class="ledger-head">
            <dt class="ledger-title">链接状态</dt>
            <span class="ledger-status-note" :class="{ warn: unavailableLinks > 0 }">
              {{ unavailableLinks > 0 ? `${formatCount(unavailableLinks)} 条停用或过期` : '全部可用' }}
            </span>
          </div>
          <dd class="ledger-primary">
            <span class="ledger-value">{{ formatCount(overview.activeLinks) }}</span>
            <span class="ledger-ratio">
              <span class="ledger-slash" aria-hidden="true">/</span>
              <span class="sr-only">共</span>
              <span>{{ formatCount(overview.totalLinks) }}</span>
            </span>
            <span class="ledger-unit">条可用</span>
          </dd>
          <dd class="ledger-meta ledger-meta-desktop">
            {{ formatCount(unavailableLinks) }} 条停用或过期
          </dd>
        </div>
      </dl>

      <section
        v-if="selectedLinkId !== null"
        ref="insightRef"
        class="insight-card"
        aria-labelledby="insight-title"
        tabindex="-1"
      >
        <header class="insight-head">
          <div class="insight-heading">
            <h2 id="insight-title">单条链接表现</h2>
            <div class="insight-link">
              <a v-if="selectedLink" class="insight-short" :href="selectedLink.shortUrl" target="_blank"
                rel="noopener noreferrer">
                {{ displayShortUrl(selectedLink) }}
                <Icon name="external" :size="15" />
              </a>
              <span v-else class="insight-short">链接 #{{ selectedLinkId }}</span>
              <span v-if="selectedLink" class="status-pill" :class="`status-${getLinkStatus(selectedLink, viewNow)}`">
                <span class="status-dot" aria-hidden="true"></span>{{ statusLabels[getLinkStatus(selectedLink, viewNow)] }}
              </span>
            </div>
            <p v-if="selectedLink" class="insight-original" :title="selectedLink.originalUrl">{{ selectedLink.originalUrl }}</p>
            <p v-if="selectedLink" class="insight-created">创建于 {{ formatDate(selectedLink.createdAt) }}</p>
          </div>
          <button class="text-button close-insight" type="button" @click="setSelectedLink(null)">
            <Icon name="close" :size="16" />
            收起
          </button>
        </header>

        <div v-if="linkLoading" class="insight-loading" role="status">
          <span class="spinner spinner-small-dark" aria-hidden="true"></span>
          正在读取这条链接的访问趋势…
        </div>
        <div v-else-if="linkError" class="inline-alert insight-error" role="alert">
          <Icon name="alert" :size="18" />
          <p>{{ linkError }}</p>
          <button class="text-action" type="button" @click="retrySelectedLink">再试一次</button>
        </div>
        <template v-else-if="linkStats">
          <dl class="insight-metrics">
            <div>
              <dt>近 {{ days }} 天点击</dt>
              <dd>{{ formatCount(linkStats.clicksInRange) }}</dd>
            </div>
            <div>
              <dt>累计点击</dt>
              <dd>{{ formatCount(linkStats.totalClicks) }}</dd>
            </div>
          </dl>
          <h3 class="insight-chart-title">每日点击</h3>
          <DailyChart
            :daily="linkStats.daily"
            :days="days"
            :now="viewNow"
            :empty-title="emptyLinkTrend.title"
            :empty-message="emptyLinkTrend.message"
          />
        </template>
      </section>

      <section class="trend-card" aria-labelledby="trend-title">
        <header class="trend-head">
          <div>
            <h2 id="trend-title">每日点击</h2>
            <div v-if="overview.clicksInRange > 0" class="chart-legend" aria-label="图例">
              <span><i class="legend-swatch legend-today"></i>今天</span>
              <span><i class="legend-swatch"></i>此前</span>
            </div>
          </div>
          <div class="trend-total">
            <span>区间合计</span>
            <strong>{{ formatCount(overview.clicksInRange) }}</strong>
            <span>次</span>
          </div>
        </header>
        <DailyChart
          :daily="overview.daily"
          :days="days"
          :now="viewNow"
          :empty-title="emptyTrend.title"
          :empty-message="emptyTrend.message"
          :empty-action-label="emptyTrend.action"
          @empty-action="emit('goLinks')"
        />
      </section>

      <VisitorPanel
        :insights="insights"
        :loading="insightsLoading"
        :error="insightsError"
        :days="days"
        :scope-name="selectedLinkId === null ? '全部链接' : '当前链接'"
        @retry="loadInsights(selectedLinkId)"
      />

      <section class="ranking-card" aria-labelledby="ranking-title">
        <header class="ranking-head">
          <div>
            <h2 id="ranking-title">链接表现</h2>
            <p>按累计点击从高到低排列，选择一条查看它在所选时间范围的变化。</p>
          </div>
        </header>

        <div v-if="linksError && links.length" class="inline-alert ranking-alert" role="alert">
          <Icon name="alert" :size="18" />
          <p>{{ linksError }}</p>
          <button class="text-action" type="button" @click="loadLinks">再试一次</button>
        </div>

        <div v-if="linksLoading && !links.length" class="ranking-loading" role="status">
          <span class="sr-only">正在加载链接表现…</span>
          <div v-for="index in 3" :key="index" class="ranking-skeleton" aria-hidden="true">
            <span class="skeleton skeleton-line skeleton-rank"></span>
            <div class="ranking-skeleton-main">
              <span class="skeleton skeleton-line skeleton-short"></span>
              <span class="skeleton skeleton-line skeleton-original"></span>
            </div>
            <span class="skeleton skeleton-line skeleton-small"></span>
          </div>
        </div>

        <div v-else-if="linksError && !links.length" class="ranking-error" role="alert">
          <p><Icon name="alert" :size="18" /> 链接列表没有加载出来：{{ linksError }}</p>
          <button class="text-action" type="button" @click="loadLinks">再试一次</button>
        </div>

        <div v-else-if="!links.length" class="ranking-empty">
          <p>暂时没有链接记录。</p>
        </div>

        <ul v-else class="perf-list" aria-label="按累计点击排序的链接">
          <li
            v-for="(link, index) in rankedLinks"
            :key="link.id"
            class="perf-item"
            :class="{ selected: link.id === selectedLinkId }"
          >
            <span class="perf-rank" aria-hidden="true">{{ String(index + 1).padStart(2, '0') }}</span>
            <div class="perf-identity">
              <a class="perf-short" :href="link.shortUrl" :title="`打开 ${link.shortUrl}`" target="_blank"
                rel="noopener noreferrer">
                {{ displayShortUrl(link) }}
                <Icon name="arrow-up-right" :size="14" />
              </a>
              <span class="perf-original" :title="link.originalUrl">{{ displayOriginalUrl(link) }}</span>
            </div>
            <span class="status-pill perf-status" :class="`status-${getLinkStatus(link, viewNow)}`">
              <span class="status-dot" aria-hidden="true"></span>{{ statusLabels[getLinkStatus(link, viewNow)] }}
            </span>
            <div class="perf-count">
              <strong>{{ formatCount(link.clickCount) }}</strong>
              <span>累计点击</span>
            </div>
            <button
              class="perf-button"
              type="button"
              :aria-pressed="link.id === selectedLinkId"
              :aria-label="`${link.id === selectedLinkId ? '收起' : '查看'} ${link.shortCode} 的访问趋势`"
              @click="toggleLinkDetail(link.id)"
            >
              {{ link.id === selectedLinkId ? '收起' : '查看' }}
              <Icon :name="link.id === selectedLinkId ? 'down' : 'chevron-right'" :size="16" />
            </button>
          </li>
        </ul>
      </section>
    </template>
  </div>
</template>

<style scoped>
.analytics-page { display: grid; grid-template-columns: minmax(0, 1fr); gap: 22px; min-width: 0; }

.analytics-heading { display: flex; align-items: flex-end; justify-content: space-between; gap: 16px 24px; flex-wrap: wrap; }
.heading-copy h1 { margin: 0; color: var(--ink); font-size: clamp(28px, 3.2vw, 34px); font-weight: 680; line-height: 1.18; letter-spacing: -0.04em; }
.heading-copy p { margin: 6px 0 0; color: var(--ink-2); font-size: 14px; line-height: 1.6; }
.range-picker { display: grid; gap: 5px; }
.range-label { color: var(--muted); font-size: 11px; font-weight: 600; letter-spacing: 0.02em; }
.range-segments { display: inline-flex; align-items: center; gap: 3px; padding: 3px; background: #e6ede4; border: 1px solid #d7e1d6; border-radius: 10px; }
.range-segments button { min-height: 36px; padding: 0 12px; color: var(--ink-2); font: inherit; font-size: 13px; font-weight: 560; white-space: nowrap; background: transparent; border: 0; border-radius: 7px; cursor: pointer; }
.range-segments button:hover { color: var(--ink); background: rgb(255 255 255 / 0.65); }
.range-segments button.active { color: #f7f9ee; font-weight: 650; background: var(--pine-800); box-shadow: 0 4px 9px -7px rgb(16 43 38 / 0.65); }

.ledger { display: grid; grid-template-columns: minmax(0, 1.35fr) minmax(0, 1fr); gap: 14px; margin: 0; }
.ledger-group { display: grid; grid-template-rows: auto 1fr auto; gap: 7px; min-width: 0; padding: 20px 24px 18px; background: var(--paper); border: 1px solid var(--line); border-radius: var(--radius-sheet); }
.ledger-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.ledger-title { color: var(--ink-2); font-size: 13px; font-weight: 580; line-height: 1.4; }
.ledger-range-tag {
  display: inline-flex;
  align-items: center;
  padding: 2px 8px;
  color: var(--pine-950);
  font-size: 11px;
  font-weight: 680;
  line-height: 1.4;
  white-space: nowrap;
  background: var(--lime);
  border-radius: 999px;
}
.ledger-status-note { display: none; font-size: 11px; font-weight: 560; color: var(--muted); white-space: nowrap; }
.ledger-status-note.warn { color: #7e4611; }
.ledger-primary { display: flex; align-items: baseline; flex-wrap: wrap; gap: 4px 8px; align-self: end; margin: 2px 0 0; min-width: 0; }
.ledger-value { color: var(--ink); font-size: clamp(28px, 3.2vw, 38px); font-variant-numeric: tabular-nums; font-weight: 690; line-height: 1.12; letter-spacing: -0.035em; }
.ledger-ratio { display: inline-flex; align-items: baseline; gap: 5px; color: var(--muted); font-size: clamp(19px, 2.1vw, 25px); font-variant-numeric: tabular-nums; font-weight: 560; line-height: 1.15; letter-spacing: -0.02em; }
.ledger-slash { color: var(--muted); font-weight: 400; }
.ledger-unit { color: var(--ink-2); font-size: 13px; font-weight: 560; line-height: 1.4; }
.ledger-meta { display: flex; align-items: center; flex-wrap: wrap; gap: 2px 7px; margin: 2px 0 0; color: var(--muted); font-size: 12px; font-variant-numeric: tabular-nums; line-height: 1.45; }
.ledger-clicks { color: #f5f8ef; background: var(--pine-900); border-color: var(--pine-900); box-shadow: 0 14px 28px -24px rgb(16 43 38 / 0.6); }
.ledger-clicks .ledger-title { color: #cfe0d7; }
.ledger-clicks .ledger-value { color: var(--lime-bright); font-size: clamp(32px, 3.5vw, 42px); }
.ledger-clicks .ledger-unit { color: #dce9e1; }
.ledger-clicks .ledger-meta { color: #b5ccc2; }

.trend-card, .ranking-card, .insight-card { min-width: 0; background: var(--paper); border: 1px solid var(--line); border-radius: var(--radius-card); }
.trend-card { padding: clamp(18px, 2.3vw, 26px); }
.trend-head { display: flex; align-items: flex-start; justify-content: space-between; flex-wrap: wrap; gap: 12px 20px; margin-bottom: 20px; }
.trend-head h2, .ranking-head h2, .insight-head h2 { margin: 0; color: var(--ink); font-size: 18px; font-weight: 680; line-height: 1.35; letter-spacing: -0.02em; }
.chart-legend { display: flex; align-items: center; gap: 14px; margin-top: 6px; color: var(--muted); font-size: 11px; line-height: 1.45; }
.chart-legend span { display: inline-flex; align-items: center; gap: 5px; }
.legend-swatch { display: inline-block; width: 8px; height: 8px; background: var(--pine-700); border-radius: 2px; }
.legend-today { background: var(--orange); }
.trend-total { display: flex; align-items: baseline; gap: 5px; color: var(--muted); font-size: 12px; }
.trend-total strong { margin-left: 3px; color: var(--ink); font-size: 25px; font-variant-numeric: tabular-nums; font-weight: 690; line-height: 1; letter-spacing: -0.025em; }
.insight-card { padding: clamp(18px, 2.3vw, 26px); scroll-margin-top: 24px; outline: none; border-color: #bfd0c4; box-shadow: 0 20px 40px -36px rgb(16 43 38 / 0.4); }
.insight-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; margin-bottom: 18px; }
.insight-heading { min-width: 0; }
.insight-link { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; margin-top: 8px; }
.insight-short { display: inline-flex; align-items: center; gap: 4px; color: var(--pine-900); font-size: 15px; font-weight: 680; line-height: 1.45; overflow-wrap: anywhere; text-decoration: none; }
.insight-short:hover { color: var(--orange-text); text-decoration: underline; text-underline-offset: 3px; }
.insight-original { margin: 7px 0 0; color: var(--ink-2); font-size: 13px; line-height: 1.6; overflow-wrap: anywhere; }
.insight-created { margin: 3px 0 0; color: var(--muted); font-size: 11px; line-height: 1.5; }
.close-insight { flex: none; display: inline-flex; align-items: center; gap: 4px; min-height: 34px; margin: -5px -6px 0 0; padding: 0 6px; color: var(--ink-2); font: inherit; font-size: 12px; font-weight: 560; background: transparent; border: 0; border-radius: 7px; cursor: pointer; }
.close-insight:hover { color: var(--ink); background: var(--sage-soft); }
.insight-loading { display: flex; align-items: center; gap: 8px; min-height: 76px; color: var(--ink-2); font-size: 13px; }
.insight-error { margin-bottom: 4px; }
.insight-metrics { display: flex; flex-wrap: wrap; gap: 14px 38px; margin: 0 0 22px; padding: 14px 0; border-top: 1px solid var(--line-soft); border-bottom: 1px solid var(--line-soft); }
.insight-metrics > div { display: grid; gap: 4px; }
.insight-metrics dt { color: var(--muted); font-size: 12px; }
.insight-metrics dd { margin: 0; color: var(--ink); font-size: 24px; font-variant-numeric: tabular-nums; font-weight: 690; line-height: 1.15; letter-spacing: -0.02em; }
.insight-chart-title { margin: 0 0 18px; color: var(--ink); font-size: 14px; font-weight: 640; }

.ranking-card { padding: clamp(18px, 2.3vw, 26px); }
.ranking-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 18px; margin-bottom: 15px; }
.ranking-head p { margin: 5px 0 0; color: var(--ink-2); font-size: 13px; line-height: 1.6; }
.ranking-alert { margin-bottom: 12px; }
.perf-list { margin: 0; padding: 0; list-style: none; }
.perf-item { display: grid; grid-template-columns: 30px minmax(0, 1fr) auto 88px 72px; align-items: center; gap: 14px; padding: 14px 8px 14px 2px; border-top: 1px solid var(--line-soft); transition: background-color 140ms ease; }
.perf-item.selected { margin-inline: -10px; padding-inline: 12px; background: #f1f7e5; border-top-color: transparent; border-radius: 9px; }
.perf-item.selected + .perf-item { border-top-color: transparent; }
.perf-rank { color: var(--muted); font-size: 11px; font-variant-numeric: tabular-nums; font-weight: 600; letter-spacing: 0.04em; text-align: center; }
.perf-identity { display: grid; gap: 4px; min-width: 0; }
.perf-short { display: inline-flex; align-items: center; gap: 4px; width: fit-content; max-width: 100%; color: var(--pine-900); font-size: 13px; font-weight: 670; line-height: 1.45; text-decoration: none; overflow-wrap: anywhere; }
.perf-short :deep(svg) { flex: none; color: var(--muted); }
.perf-short:hover { color: var(--orange-text); text-decoration: underline; text-underline-offset: 3px; }
.perf-original { overflow: hidden; color: var(--ink-2); font-size: 12px; line-height: 1.5; text-overflow: ellipsis; white-space: nowrap; }
.perf-count { display: grid; justify-items: end; gap: 2px; min-width: 0; text-align: right; }
.perf-count strong { color: var(--ink); font-size: 15px; font-variant-numeric: tabular-nums; font-weight: 690; line-height: 1.25; }
.perf-count span { color: var(--muted); font-size: 10px; white-space: nowrap; }
.perf-button { display: inline-flex; align-items: center; justify-content: center; gap: 2px; min-height: 37px; padding: 0 9px; color: var(--pine-900); font: inherit; font-size: 12px; font-weight: 620; background: transparent; border: 1px solid var(--line); border-radius: 8px; cursor: pointer; }
.perf-button:hover { background: var(--sage-soft); border-color: #c2d3c7; }
.perf-button[aria-pressed="true"] { background: var(--pine-900); border-color: var(--pine-900); color: #f5f8ef; }
.ranking-loading, .ranking-error, .ranking-empty { color: var(--ink-2); font-size: 13px; }
.ranking-skeleton { display: flex; align-items: center; gap: 14px; min-height: 67px; padding: 12px 2px; border-top: 1px solid var(--line-soft); }
.skeleton-rank { flex: none; width: 20px; }
.ranking-skeleton-main { display: grid; flex: 1; gap: 9px; min-width: 0; }
.skeleton-small { flex: none; width: 72px; }
.ranking-error { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 10px; padding: 15px 0 2px; border-top: 1px solid var(--line-soft); }
.ranking-error p { display: flex; align-items: center; gap: 7px; margin: 0; }
.ranking-empty { padding: 18px 0 3px; border-top: 1px solid var(--line-soft); }

.analytics-loading { display: grid; grid-template-columns: minmax(0, 1fr); gap: 20px; min-width: 0; }
.ledger-skeleton { display: grid; grid-template-columns: minmax(0, 1.35fr) minmax(0, 1fr); gap: 14px; }
.ledger-skeleton-card { display: grid; gap: 10px; padding: 20px 24px 18px; background: var(--paper); border: 1px solid var(--line); border-radius: var(--radius-sheet); }
.skeleton-kpi-label { width: 28%; height: 12px; }
.skeleton-kpi-value { width: 46%; height: 34px; }
.skeleton-kpi-note { width: 42%; height: 11px; }
.chart-skeleton { min-height: 300px; padding: 24px; background: var(--paper); border: 1px solid var(--line); border-radius: var(--radius-card); }
.chart-skeleton-head { display: flex; flex-direction: column; gap: 10px; }
.chart-skeleton-bars { display: flex; align-items: flex-end; gap: clamp(5px, 1.5vw, 20px); height: 180px; margin-top: 32px; padding-inline: 14px; }
.chart-skeleton-bars span { flex: 1; min-width: 4px; background: #e6ede5; border-radius: 4px 4px 1px 1px; animation: skeleton-pulse 1.4s ease-in-out infinite; }

.analytics-error, .analytics-empty { min-height: 340px; justify-content: center; }
.analytics-error p, .analytics-empty p { max-width: 440px; }

@media (max-width: 740px) {
  .analytics-page { gap: 12px; }
  .analytics-heading { align-items: center; gap: 8px 12px; }
  .heading-copy h1 { font-size: 24px; }
  .heading-copy p { display: none; }
  .range-picker { width: 100%; gap: 0; }
  .range-label {
    position: absolute;
    width: 1px;
    height: 1px;
    padding: 0;
    margin: -1px;
    overflow: hidden;
    clip: rect(0, 0, 0, 0);
    white-space: nowrap;
    border: 0;
  }
  .range-segments { width: 100%; }
  .range-segments button { flex: 1; min-height: 44px; padding-inline: 6px; }
  .ledger, .ledger-skeleton { grid-template-columns: 1fr; gap: 8px; }
  .ledger-group, .ledger-skeleton-card { gap: 3px; padding: 11px 14px 10px; }
  .ledger-title { font-size: 12px; }
  .ledger-status-note { display: inline-flex; }
  .ledger-meta-desktop { display: none; }
  .ledger-clicks .ledger-value { font-size: 28px; }
  .ledger-value { font-size: 24px; }
  .ledger-ratio { font-size: 18px; }
  .ledger-unit { font-size: 12px; }
  .ledger-meta { margin-top: 1px; font-size: 11px; }
  .trend-card, .ranking-card, .insight-card { padding: 14px 14px 12px; }
  .insight-card { scroll-margin-top: 64px; }
  .trend-head { align-items: center; gap: 6px 12px; margin-bottom: 12px; }
  .trend-head h2, .ranking-head h2, .insight-head h2 { font-size: 16px; }
  .chart-legend { margin-top: 4px; gap: 12px; }
  .trend-total strong { font-size: 21px; }
  .close-insight { min-height: 44px; }
  .perf-short { min-height: 44px; }
  .perf-item { grid-template-columns: 22px minmax(0, 1fr) auto; gap: 8px 9px; padding: 13px 2px; }
  .perf-rank { grid-column: 1; grid-row: 1 / 3; align-self: start; padding-top: 3px; text-align: left; }
  .perf-identity { grid-column: 2; grid-row: 1; }
  .perf-status { grid-column: 3; grid-row: 1; align-self: start; }
  .perf-count { grid-column: 2; grid-row: 2; display: flex; align-items: baseline; justify-items: start; gap: 5px; text-align: left; }
  .perf-count strong { font-size: 13px; }
  .perf-button { grid-column: 3; grid-row: 2; justify-self: end; min-height: 44px; }
  .perf-item.selected { margin-inline: -8px; padding-inline: 10px; }
  .ranking-skeleton .skeleton-small { display: none; }
  .insight-head { flex-wrap: wrap; }
  .insight-card .insight-head { margin-bottom: 14px; }
  .insight-card .insight-metrics { margin-bottom: 16px; padding-block: 11px; }
  .insight-chart-title { margin-bottom: 12px; }
}

@media (max-width: 420px) {
  .ledger-group, .ledger-skeleton-card { padding: 10px 13px 9px; }
  .ledger-clicks .ledger-value { font-size: 26px; }
  .ledger-value { font-size: 22px; }
  .ledger-ratio { font-size: 17px; }
  .perf-rank { display: none; }
  .perf-item { grid-template-columns: minmax(0, 1fr) auto; }
  .perf-identity { grid-column: 1; }
  .perf-count { grid-column: 1; }
  .perf-status { grid-column: 2; }
  .perf-button { grid-column: 2; }
}
</style>
