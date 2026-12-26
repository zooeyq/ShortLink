<script setup lang="ts">
import { computed } from 'vue'
import type { BreakdownItem, VisitorInsights } from '../types/visitor'
import { formatCount, formatDateTime } from '../utils/link-format'
import Icon from './Icon.vue'

const props = defineProps<{
  insights: VisitorInsights | null
  loading: boolean
  error: string
  days: number
  scopeName: string
}>()

const emit = defineEmits<{ retry: [] }>()

const groups = computed(() => {
  const data = props.insights
  if (!data) return []
  return [
    { key: 'browsers', title: '浏览器', rows: data.browsers },
    { key: 'operatingSystems', title: '操作系统', rows: data.operatingSystems },
    { key: 'devices', title: '设备', rows: data.devices },
    { key: 'sources', title: '来源', rows: data.sources },
  ]
})

const visitsPerVisitor = computed(() => {
  const data = props.insights
  if (!data || data.uniqueVisitors === 0) return '0'
  return (data.clicksInRange / data.uniqueVisitors).toFixed(1)
})

function peak(rows: BreakdownItem[]): number {
  return rows.reduce((max, row) => Math.max(max, row.clicks), 0)
}

function barWidth(row: BreakdownItem, rows: BreakdownItem[]): string {
  const max = peak(rows)
  if (max <= 0 || row.clicks <= 0) return '0%'
  return `${Math.max(4, Math.round(row.clicks / max * 100))}%`
}

function readable(value: string | null | undefined): string {
  return value?.trim() || '未知'
}

function displayShortUrl(value: string): string {
  try {
    const parsed = new URL(value)
    return parsed.host + parsed.pathname
  } catch {
    return value
  }
}

function displayOriginalUrl(value: string): string {
  return value.replace(/^https?:\/\//i, '')
}
</script>

<template>
  <section class="visitors-card" aria-labelledby="visitors-title" :aria-busy="loading">
    <header class="visitors-head">
      <div>
        <h2 id="visitors-title">访客画像</h2>
        <p>从设备、来源和访问轨迹，看见短链背后的每一次抵达。</p>
      </div>
      <span class="scope-badge">{{ scopeName }} · 近 {{ days }} 天</span>
    </header>

    <div v-if="loading" class="visitor-loading" role="status">
      <span class="spinner spinner-small-dark" aria-hidden="true"></span>
      正在整理访客画像…
    </div>

    <div v-else-if="error" class="inline-alert visitor-error" role="alert">
      <Icon name="alert" :size="18" />
      <p>{{ error }}</p>
      <button class="text-action" type="button" @click="emit('retry')">再试一次</button>
    </div>

    <template v-else-if="insights">
      <div v-if="insights.clicksInRange === 0" class="visitor-empty">
        <span class="visitor-empty-icon" aria-hidden="true"><Icon name="globe" :size="20" /></span>
        <div>
          <strong>近 {{ days }} 天还没有访客记录</strong>
          <p>分享短链接后，新的访问会按匿名访客标识整理在这里。</p>
        </div>
      </div>

      <template v-else>
        <dl class="visitor-scoreboard">
          <div class="score-primary">
            <dt>独立访客</dt>
            <dd>{{ formatCount(insights.uniqueVisitors) }}</dd>
            <span>按匿名访客标识估算</span>
          </div>
          <div>
            <dt>区间点击</dt>
            <dd>{{ formatCount(insights.clicksInRange) }}</dd>
            <span>所选时间范围</span>
          </div>
          <div>
            <dt>人均访问</dt>
            <dd>{{ visitsPerVisitor }}</dd>
            <span>次 / 位访客</span>
          </div>
        </dl>

        <div class="visitor-grid">
          <div v-for="group in groups" :key="group.key" class="breakdown-group">
            <h3>{{ group.title }}</h3>
            <p v-if="!group.rows.length" class="breakdown-empty">暂无数据</p>
            <ul v-else class="breakdown-list">
              <li v-for="row in group.rows" :key="row.label">
                <div class="breakdown-label">
                  <span>{{ readable(row.label) }}</span>
                  <strong>{{ formatCount(row.clicks) }}</strong>
                </div>
                <div class="breakdown-track" aria-hidden="true">
                  <span :style="{ width: barWidth(row, group.rows) }"></span>
                </div>
              </li>
            </ul>
          </div>
        </div>

        <div class="visit-section">
          <div class="visit-heading">
            <h3>最近访问</h3>
            <span>{{ insights.recentVisits.length ? `最近 ${formatCount(insights.recentVisits.length)} 条` : '暂无记录' }}</span>
          </div>
          <p v-if="!insights.recentVisits.length" class="visit-empty">这个时间范围内还没有访问明细。</p>
          <ol v-else class="visit-list">
            <li v-for="(visit, index) in insights.recentVisits" :key="`${visit.linkId}-${visit.accessedAt}-${index}`">
              <div class="visit-main">
                <a class="visit-short" :href="visit.shortUrl" :title="`打开 ${visit.shortUrl}`" target="_blank"
                  rel="noopener noreferrer">
                  {{ displayShortUrl(visit.shortUrl) }}
                  <Icon name="arrow-up-right" :size="13" />
                </a>
                <span class="visit-original" :title="visit.originalUrl">{{ displayOriginalUrl(visit.originalUrl) }}</span>
              </div>
              <dl class="visit-meta">
                <div><dt>时间</dt><dd><time>{{ formatDateTime(visit.accessedAt) }}</time></dd></div>
                <div><dt>来源</dt><dd>{{ readable(visit.source) }}</dd></div>
                <div><dt>设备</dt><dd>{{ readable(visit.device) }} · {{ readable(visit.browser) }}</dd></div>
              </dl>
            </li>
          </ol>
        </div>
      </template>
    </template>
  </section>
</template>

<style scoped>
.visitors-card { padding: clamp(20px, 2.5vw, 29px); background: var(--paper); border: 1px solid var(--line); border-radius: var(--radius-card); }
.visitors-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px 24px; flex-wrap: wrap; margin-bottom: 19px; }
.visitors-head h2 { margin: 0; color: var(--ink); font-size: 19px; font-weight: 680; line-height: 1.35; letter-spacing: -0.02em; }
.visitors-head p { margin: 6px 0 0; color: var(--ink-2); font-size: 13px; line-height: 1.65; }
.scope-badge { display: inline-flex; align-items: center; min-height: 28px; padding: 0 10px; color: var(--pine-800); font-size: 11px; font-weight: 600; background: var(--sage-soft); border-radius: 7px; white-space: nowrap; }
.visitor-loading { display: flex; align-items: center; gap: 8px; min-height: 76px; color: var(--ink-2); font-size: 13px; }
.visitor-error { margin-bottom: 4px; }

.visitor-scoreboard { display: flex; flex-wrap: wrap; margin: 0; overflow: hidden; background: #f7f9f4; border: 1px solid var(--line-soft); border-radius: 11px; }
.visitor-scoreboard > div { flex: 1 1 150px; display: grid; gap: 2px; padding: 14px 18px; border-left: 1px solid var(--line-soft); }
.visitor-scoreboard > div:first-child { border-left: 0; }
.visitor-scoreboard dt { color: var(--ink-2); font-size: 12px; }
.visitor-scoreboard dd { margin: 0; color: var(--ink); font-size: 25px; font-variant-numeric: tabular-nums; font-weight: 690; line-height: 1.25; letter-spacing: -0.025em; }
.visitor-scoreboard span { color: var(--muted); font-size: 10px; line-height: 1.5; }
.visitor-scoreboard .score-primary { background: var(--pine-900); }
.visitor-scoreboard .score-primary dt { color: #c7d8cf; }
.visitor-scoreboard .score-primary dd { color: var(--lime-bright); }
.visitor-scoreboard .score-primary span { color: #9db6ab; }

.visitor-empty { display: flex; align-items: flex-start; gap: 13px; padding: 17px 18px; color: var(--ink-2); background: #f7f9f2; border: 1px solid var(--line-soft); border-radius: 11px; }
.visitor-empty-icon { display: inline-grid; place-items: center; flex: none; width: 40px; height: 40px; color: var(--pine-700); background: var(--sage-soft); border: 1px solid #d1e0d6; border-radius: 11px; }
.visitor-empty strong { display: block; color: var(--ink); font-size: 14px; font-weight: 640; line-height: 1.5; }
.visitor-empty p { margin: 4px 0 0; font-size: 13px; line-height: 1.65; }

.visitor-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 19px 32px; margin-top: 22px; }
.breakdown-group h3, .visit-heading h3 { margin: 0 0 11px; color: var(--ink); font-size: 13px; font-weight: 650; }
.breakdown-list { display: grid; gap: 12px; margin: 0; padding: 0; list-style: none; }
.breakdown-label { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; margin-bottom: 5px; font-size: 12px; line-height: 1.5; }
.breakdown-label span { overflow: hidden; color: var(--ink-2); text-overflow: ellipsis; white-space: nowrap; }
.breakdown-label strong { flex: none; color: var(--ink); font-variant-numeric: tabular-nums; font-weight: 620; }
.breakdown-track { height: 5px; overflow: hidden; background: #e8eee5; border-radius: 5px; }
.breakdown-track span { display: block; height: 100%; background: var(--pine-700); border-radius: inherit; }
.breakdown-group:nth-child(2n) .breakdown-track span { background: #8aa34e; }
.breakdown-empty { margin: 0; color: var(--muted); font-size: 12px; line-height: 1.6; }

.visit-section { margin-top: 24px; padding-top: 19px; border-top: 1px solid var(--line-soft); }
.visit-heading { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; margin-bottom: 4px; }
.visit-heading h3 { margin-bottom: 0; }
.visit-heading span { color: var(--muted); font-size: 11px; }
.visit-empty { margin: 9px 0 0; color: var(--muted); font-size: 12px; }
.visit-list { margin: 0; padding: 0; list-style: none; }
.visit-list > li { display: flex; align-items: center; justify-content: space-between; gap: 14px 24px; padding: 13px 0; border-top: 1px solid var(--line-soft); }
.visit-list > li:first-child { border-top: 0; }
.visit-main { display: grid; gap: 4px; flex: 1 1 260px; min-width: 0; }
.visit-short { display: inline-flex; align-items: center; gap: 4px; width: fit-content; max-width: 100%; min-height: 20px; color: var(--pine-900); font-size: 13px; font-weight: 650; line-height: 1.45; text-decoration: none; overflow-wrap: anywhere; }
.visit-short :deep(svg) { flex: none; color: var(--muted); }
.visit-short:hover { color: var(--orange-text); text-decoration: underline; text-underline-offset: 3px; }
.visit-original { overflow: hidden; color: var(--muted); font-size: 12px; line-height: 1.5; text-overflow: ellipsis; white-space: nowrap; }
.visit-meta { display: flex; align-items: center; justify-content: flex-end; flex-wrap: wrap; gap: 7px 18px; margin: 0; }
.visit-meta > div { display: grid; gap: 2px; min-width: 0; }
.visit-meta dt { color: var(--muted); font-size: 10px; line-height: 1.4; }
.visit-meta dd { margin: 0; color: var(--ink-2); font-size: 11px; line-height: 1.5; white-space: nowrap; }
.visit-meta time { font-variant-numeric: tabular-nums; }

@media (max-width: 780px) {
  .visitor-grid { grid-template-columns: 1fr; gap: 19px; }
  .visit-list > li { display: grid; gap: 10px; }
  .visit-short { min-height: 44px; }
  .visit-meta { justify-content: flex-start; gap: 8px 22px; }
  .visit-meta dd { white-space: normal; }
}
@media (max-width: 500px) {
  .visitors-card { padding: 19px 16px; }
  .visitor-scoreboard { display: grid; grid-template-columns: 1fr 1fr; }
  .visitor-scoreboard .score-primary { grid-column: 1 / -1; border-bottom: 1px solid var(--line-soft); }
  .visitor-scoreboard > div { border-left: 0; padding: 12px 14px; }
  .visitor-scoreboard > div:nth-child(3) { border-left: 1px solid var(--line-soft); }
  .visitor-scoreboard dd { font-size: 24px; }
}
</style>
