<script setup lang="ts">
import { computed } from 'vue'
import type { DailyClicks } from '../types/analytics'
import { formatCount, isToday } from '../utils/link-format'
import Icon from './Icon.vue'

const props = defineProps<{
  daily: DailyClicks[]
  days: 7 | 30 | 90
  now: number
  emptyTitle: string
  emptyMessage: string
  emptyActionLabel?: string
}>()
const emit = defineEmits<{ emptyAction: [] }>()

const total = computed(() => props.daily.reduce((sum, item) => sum + item.clicks, 0))
const maxClicks = computed(() => props.daily.reduce((max, item) => Math.max(max, item.clicks), 0))

function niceMax(value: number): number {
  if (value <= 4) return 4
  const rough = value / 4
  const magnitude = 10 ** Math.floor(Math.log10(rough))
  const fraction = rough / magnitude
  const step = fraction <= 1 ? 1 : fraction <= 2 ? 2 : fraction <= 5 ? 5 : 10
  return Math.ceil(value / (step * magnitude)) * (step * magnitude)
}

const yMax = computed(() => niceMax(maxClicks.value))
const ticks = computed(() => [yMax.value, yMax.value / 2, 0])
const tickPositions = computed(() => [0, 50, 100])

const labelStep = computed(() => props.days <= 7 ? 1 : props.days <= 30 ? 5 : 15)

function showLabel(index: number): boolean {
  return index % labelStep.value === 0 || index === props.daily.length - 1
}

function shortDate(value: string): string {
  const [, month, day] = value.split('-')
  return `${Number(month)}/${Number(day)}`
}

function barStyle(clicks: number) {
  if (clicks === 0) return { height: '2px' }
  return { height: `${Math.max((clicks / yMax.value) * 100, 2.5)}%` }
}

const chartLabel = computed(() => {
  const period = `近 ${props.days} 天`
  if (total.value === 0) return `${period}每日访问柱状图：这段时间还没有访问`
  return `${period}每日访问柱状图：共 ${total.value} 次点击，单日最高 ${maxClicks.value} 次`
})

const chartMinWidth = computed(() => props.days === 7 ? '0' : props.days === 30 ? '680px' : '920px')
const densityClass = computed(() => (props.days === 90 ? 'is-90' : props.days === 30 ? 'is-30' : ''))
</script>

<template>
  <div class="daily-chart">
    <div v-if="total === 0" class="daily-empty">
      <span class="daily-empty-icon" aria-hidden="true"><Icon name="analytics" :size="23" /></span>
      <div class="daily-empty-copy">
        <strong>{{ emptyTitle }}</strong>
        <p>{{ emptyMessage }}</p>
      </div>
      <button
        v-if="emptyActionLabel"
        class="secondary-button daily-empty-action"
        type="button"
        @click="emit('emptyAction')"
      >
        {{ emptyActionLabel }}
        <Icon name="arrow" :size="17" />
      </button>
    </div>

    <template v-else>
      <div class="chart-scroll">
        <div class="chart-inner" :style="{ minWidth: chartMinWidth }">
          <div class="y-axis" aria-hidden="true">
            <span v-for="(tick, index) in ticks" :key="index" :style="{ top: `${tickPositions[index]}%` }">
              {{ formatCount(Math.round(tick)) }}
            </span>
          </div>

          <div class="plot" role="img" :aria-label="chartLabel">
            <div class="grid-lines" aria-hidden="true">
              <span v-for="index in 3" :key="index"></span>
            </div>
            <div class="bars" :class="densityClass" :style="{ '--columns': daily.length }" aria-hidden="true">
              <div
                v-for="item in daily"
                :key="item.date"
                class="bar-column"
                :title="`${item.date}：${item.clicks} 次点击`"
              >
                <span
                  class="bar"
                  :class="{ zero: item.clicks === 0, today: isToday(item.date, now) }"
                  :style="barStyle(item.clicks)"
                ></span>
              </div>
            </div>
            <div class="x-labels" :class="densityClass" :style="{ '--columns': daily.length }" aria-hidden="true">
              <span v-for="(item, index) in daily" :key="item.date" :class="{ invisible: !showLabel(index) }">
                {{ shortDate(item.date) }}
              </span>
            </div>
          </div>
        </div>
      </div>

      <div class="chart-foot">
        <details class="data-details">
          <summary>查看每日数据表</summary>
          <div class="data-table-wrap">
            <table>
              <caption class="sr-only">近 {{ days }} 天每日点击数据</caption>
              <thead>
                <tr><th scope="col">日期</th><th scope="col">点击</th></tr>
              </thead>
              <tbody>
                <tr v-for="item in daily" :key="item.date">
                  <th scope="row">{{ item.date }}</th>
                  <td>{{ formatCount(item.clicks) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </details>
        <span v-if="days > 7" class="scroll-hint">左右滑动查看完整区间</span>
      </div>
    </template>
  </div>
</template>

<style scoped>
.daily-chart { min-width: 0; max-width: 100%; }
.daily-empty { display: flex; align-items: center; flex-wrap: wrap; gap: 13px 15px; padding: 20px; background: #f7f9f2; border: 1px solid var(--line-soft); border-radius: 12px; }
.daily-empty-icon { display: inline-grid; place-items: center; flex: none; width: 46px; height: 46px; color: var(--pine-700); background: var(--sage-soft); border: 1px solid #d1e0d6; border-radius: 13px; }
.daily-empty-copy { flex: 1 1 220px; min-width: 0; }
.daily-empty-copy strong { display: block; color: var(--ink); font-size: 14px; font-weight: 650; line-height: 1.5; }
.daily-empty-copy p { margin: 4px 0 0; color: var(--ink-2); font-size: 13px; line-height: 1.65; }
.daily-empty-action { flex: none; min-height: 40px; }
.chart-scroll { max-width: 100%; overflow-x: auto; overscroll-behavior-x: contain; padding-bottom: 3px; scrollbar-color: #b8c7bd transparent; scrollbar-width: thin; -webkit-overflow-scrolling: touch; }
.chart-inner { display: grid; grid-template-columns: 34px minmax(0, 1fr); gap: 10px; align-items: stretch; padding-top: 5px; }
.y-axis { position: relative; height: 220px; color: var(--muted); font-size: 11px; font-variant-numeric: tabular-nums; line-height: 1; }
.y-axis span { position: absolute; right: 0; transform: translateY(-50%); }
.plot { position: relative; min-width: 0; }
.grid-lines { position: absolute; inset: 0 0 auto; z-index: 0; display: flex; flex-direction: column; justify-content: space-between; height: 220px; pointer-events: none; }
.grid-lines span { display: block; width: 100%; border-top: 1px dashed #dce6dd; }
.grid-lines span:last-child { border-top-style: solid; border-top-color: #b9cbc0; }
.bars { position: relative; z-index: 1; display: grid; grid-template-columns: repeat(var(--columns), minmax(0, 1fr)); align-items: end; gap: clamp(4px, 0.8vw, 10px); height: 220px; }
.bars.is-30 { gap: 3px; }
.bars.is-90 { gap: 2px; }
.bar-column { display: flex; align-items: flex-end; justify-content: center; height: 100%; min-width: 0; border-radius: 6px 6px 0 0; }
.bar-column:hover { background: linear-gradient(to top, rgb(26 84 71 / 0.06), transparent 58%); }
.bar { display: block; width: min(100%, 36px); min-height: 2px; background: var(--pine-700); border-radius: 4px 4px 1px 1px; transition: background-color 140ms ease; }
.bar.today { background: var(--orange); }
.bar.zero { background: #bdcbbf; border-radius: 2px; }
.bar-column:hover .bar:not(.today):not(.zero) { background: var(--pine-900); }
.x-labels { display: grid; grid-template-columns: repeat(var(--columns), minmax(0, 1fr)); gap: clamp(4px, 0.8vw, 10px); min-height: 24px; margin-top: 7px; color: var(--muted); font-size: 11px; font-variant-numeric: tabular-nums; line-height: 1.45; text-align: center; white-space: nowrap; }
.x-labels.is-30 { gap: 3px; }
.x-labels.is-90 { gap: 2px; }
.x-labels span { display: flex; justify-content: center; min-width: 0; }
.x-labels span:first-child { justify-content: flex-start; }
.x-labels span:last-child { justify-content: flex-end; }
.x-labels .invisible { visibility: hidden; }

.chart-foot { display: flex; align-items: flex-start; justify-content: space-between; gap: 10px; margin-top: 12px; padding-top: 10px; border-top: 1px solid var(--line-soft); }
.data-details { flex: 1; min-width: 0; }
.data-details summary { display: inline-flex; align-items: center; min-height: 32px; color: var(--ink-2); font-size: 12px; font-weight: 560; border-radius: 6px; cursor: pointer; }
.data-details summary:hover { color: var(--pine-900); }
.scroll-hint { display: none; flex: none; padding-top: 12px; color: var(--muted); font-size: 11px; line-height: 1.4; white-space: nowrap; }
.data-table-wrap { max-height: 220px; margin-top: 8px; overflow: auto; border: 1px solid var(--line-soft); border-radius: 8px; }
.data-table-wrap table { width: 100%; border-collapse: collapse; font-size: 12px; font-variant-numeric: tabular-nums; text-align: left; }
.data-table-wrap th, .data-table-wrap td { padding: 7px 12px; border-bottom: 1px solid var(--line-soft); }
.data-table-wrap tr:last-child th, .data-table-wrap tr:last-child td { border-bottom: 0; }
.data-table-wrap thead th { position: sticky; top: 0; color: var(--muted); font-size: 11px; font-weight: 600; background: #f8faf6; }
.data-table-wrap td { text-align: right; }

@media (max-width: 960px) {
  .scroll-hint { display: inline-block; }
}

@media (max-width: 740px) {
  .daily-empty { align-items: flex-start; padding: 16px; }
  .daily-empty-action { min-height: 44px; margin-left: 59px; }
  .y-axis, .grid-lines, .bars { height: 170px; }
  .chart-foot { margin-top: 8px; padding-top: 6px; }
  .data-details summary { min-height: 44px; }
}
</style>
