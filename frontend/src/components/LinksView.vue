<script setup lang="ts">
import { computed, nextTick, onUnmounted, ref } from 'vue'
import { useLinks, type StatusFilter } from '../hooks/useLinks'
import type { CreateLinkRequest, LinkStatus, ShortLink } from '../types/link'
import { MAX_REMARK_LENGTH, remarkLength } from '../utils/link-remark'
import {
  formatCount, formatDate, formatDateTime, formatRelativeTime, getLinkStatus, statusLabels,
} from '../utils/link-format'
import Icon from './Icon.vue'
import BatchCreateDialog from './BatchCreateDialog.vue'

const props = defineProps<{ initialGroupId?: number | null }>()
const emit = defineEmits<{ analytics: [id: number]; expired: [] }>()

const {
  links, groups, visibleLinks, groupScopedLinks, groupFilterId, createGroupId, activeGroup,
  query, originalUrl, remark, customCode, expiresAt, createdLink, batchResult,
  remarkSaving, remarkError, saveRemark,
  loading, creating, creatingBatch, batchError, updating, moving, deleting, listError, formError, notice, noticeTone,
  statusFilter, statusCounts, now,
  reload, create, createBatch, toggle, move, remove, notify, groupName, clearFeedback,
  clearBatchResult, resetFilters,
} = useLinks(() => emit('expired'), props.initialGroupId ?? null)

const urlInput = ref<HTMLInputElement | null>(null)
const remarkDialog = ref<HTMLDialogElement | null>(null)
const linkToRemark = ref<ShortLink | null>(null)
const remarkDraft = ref('')

async function openRemark(link: ShortLink) {
  linkToRemark.value = link
  remarkDraft.value = link.remark ?? ''
  remarkError.value = ''
  await nextTick()
  remarkDialog.value?.showModal()
}

async function submitRemark() {
  if (linkToRemark.value && await saveRemark(linkToRemark.value, remarkDraft.value)) {
    remarkDialog.value?.close()
    await nextTick()
    if (document.activeElement === document.body) {
      document.getElementById('link-search')?.focus()
    }
  }
}
const deleteDialog = ref<HTMLDialogElement | null>(null)
const moveDialog = ref<HTMLDialogElement | null>(null)
const linkToDelete = ref<ShortLink | null>(null)
const linkToMove = ref<ShortLink | null>(null)
const moveTarget = ref<number | null>(null)
const showBatch = ref(false)
const manualUrl = ref('')
const manualInput = ref<HTMLInputElement | null>(null)
const mobileOptionsOpen = ref(false)
const copiedKey = ref('')
let copiedTimer = 0

const statusOptions: { value: StatusFilter; label: string }[] = [
  { value: 'all', label: '全部' },
  { value: 'active', label: '启用中' },
  { value: 'inactive', label: '已停用' },
  { value: 'expired', label: '已过期' },
]

const isInitialLoading = computed(() => loading.value && links.value.length === 0)
const deletingTarget = computed(() => {
  const target = linkToDelete.value
  return target ? deleting.has(target.id) : false
})
const movingTarget = computed(() => linkToMove.value ? moving.has(linkToMove.value.id) : false)
const filledOptionsCount = computed(() => {
  let count = 0
  if (customCode.value.trim()) count += 1
  if (expiresAt.value) count += 1
  if (createGroupId.value !== null) count += 1
  return count
})
const selectedCreateGroupTitle = computed(() => groupName(createGroupId.value))
const selectedFilterGroupTitle = computed(() => {
  if (groupFilterId.value === null) return '全部分组'
  const matched = groups.value.find(group => group.id === groupFilterId.value)
  return matched ? `${matched.name}（${matched.linkCount}）` : '全部分组'
})
const selectedMoveGroupTitle = computed(() => groupName(moveTarget.value))

function filterCount(value: StatusFilter) {
  return value === 'all' ? groupScopedLinks.value.length : statusCounts.value[value as LinkStatus]
}

function setFilter(value: StatusFilter) {
  statusFilter.value = value
}

function clearSearch() {
  query.value = ''
}

function clearAllFilters() {
  resetFilters()
}

function displayShortUrl(link: ShortLink) {
  try {
    const parsed = new URL(link.shortUrl)
    return parsed.host + parsed.pathname
  } catch {
    return link.shortUrl
  }
}

function displayOriginalUrl(link: { originalUrl: string }) {
  return link.originalUrl.replace(/^https?:\/\//i, '')
}

function focusComposer() {
  const reduce = window.matchMedia('(prefers-reduced-motion: reduce)').matches
  urlInput.value?.focus({ preventScroll: true })
  urlInput.value?.scrollIntoView({ block: 'center', behavior: reduce ? 'auto' : 'smooth' })
}

function markCopied(key: string) {
  window.clearTimeout(copiedTimer)
  copiedKey.value = key
  copiedTimer = window.setTimeout(() => { copiedKey.value = '' }, 1800)
}

async function copy(value: string, key = '', message = '短链接已复制') {
  try {
    if (!navigator.clipboard?.writeText) throw new Error('clipboard unavailable')
    await navigator.clipboard.writeText(value)
    if (key) markCopied(key)
    notify(message)
  } catch {
    manualUrl.value = value
    await nextTick()
    manualInput.value?.focus()
    manualInput.value?.select()
  }
}

function closeManual() {
  manualUrl.value = ''
}

function selectManual() {
  manualInput.value?.focus()
  manualInput.value?.select()
}

async function copyLink(link: ShortLink) {
  await copy(link.shortUrl, `link-${link.id}`)
}

function askMove(link: ShortLink) {
  linkToMove.value = link
  moveTarget.value = link.groupId
  void nextTick(() => {
    if (moveDialog.value && !moveDialog.value.open) moveDialog.value.showModal()
  })
}

function closeMoveDialog() {
  if (movingTarget.value) return
  if (moveDialog.value?.open) moveDialog.value.close()
  else linkToMove.value = null
}

async function confirmMove() {
  const target = linkToMove.value
  if (!target || movingTarget.value) return
  const moved = await move(target, moveTarget.value)
  if (moved && moveDialog.value?.open) moveDialog.value.close()
}

async function handleBatch(items: CreateLinkRequest[]) {
  const ok = await createBatch(items)
  if (ok) showBatch.value = false
}

function askDelete(link: ShortLink) {
  linkToDelete.value = link
  void nextTick(() => {
    if (deleteDialog.value && !deleteDialog.value.open) deleteDialog.value.showModal()
  })
}

function closeDeleteDialog() {
  if (deletingTarget.value) return
  if (deleteDialog.value?.open) deleteDialog.value.close()
  else linkToDelete.value = null
}

function onDeleteCancel(event: Event) {
  if (deletingTarget.value) event.preventDefault()
}

async function confirmDelete() {
  const target = linkToDelete.value
  if (!target || deletingTarget.value) return
  const removed = await remove(target)
  if (removed && deleteDialog.value?.open) deleteDialog.value.close()
}

onUnmounted(() => {
  window.clearTimeout(copiedTimer)
  if (deleteDialog.value?.open) deleteDialog.value.close()
  if (moveDialog.value?.open) moveDialog.value.close()
})
</script>

<template>
  <div class="links-page">
    <header class="page-heading">
      <h1>短链接</h1>
      <p>缩短一个地址，也看清它去往哪里。</p>
    </header>

    <section class="composer" aria-labelledby="composer-title">
      <div class="composer-intro">
        <div>
          <h2 id="composer-title">收短一个地址</h2>
          <p>粘贴原网址立即生成短链，按需补充后缀、到期时间或分组。</p>
        </div>
        <div class="composer-tools">
          <button class="secondary-button batch-trigger" type="button" @click="showBatch = true">
            <Icon name="list" :size="17" />
            批量生成
          </button>
          <svg class="composer-motif" viewBox="0 0 108 70" fill="none" aria-hidden="true">
            <path d="M7 12h65M55 4l8 8-8 8M7 35h45M7 58h67" stroke="#9bada5" stroke-width="2.2"
              stroke-linecap="round" stroke-linejoin="round" />
            <circle cx="93" cy="58" r="5" fill="#C74A1D" />
          </svg>
        </div>
      </div>

      <form class="composer-form" novalidate @submit.prevent="create">
        <div class="composer-primary-row">
          <div class="field url-field">
            <label for="original-url">原网址</label>
            <div class="control url-control">
              <Icon name="link" :size="20" />
              <input
                id="original-url"
                ref="urlInput"
                v-model="originalUrl"
                name="originalUrl"
                type="url"
                inputmode="url"
                autocomplete="url"
                placeholder="https://example.com/一段很长的地址"
                aria-describedby="composer-hint"
                @input="clearFeedback"
              >
            </div>
          </div>

          <div class="field create-remark-field">
            <label for="create-remark">备注（选填）</label>
            <div class="control">
              <input id="create-remark" v-model="remark" name="remark" type="text"
                :disabled="creating" placeholder="例如：微信公众号推广活动"
                aria-describedby="create-remark-limit" @input="clearFeedback">
            </div>
            <small id="create-remark-limit" :class="{ 'remark-limit-error': remarkLength(remark) > MAX_REMARK_LENGTH }">
              {{ remarkLength(remark) }} / {{ MAX_REMARK_LENGTH }} 字符
            </small>
          </div>
          <button class="primary-button create-button" type="submit" :disabled="creating">
            <span v-if="creating" class="spinner" aria-hidden="true"></span>
            <span>{{ creating ? '正在生成…' : '生成短链' }}</span>
            <Icon v-if="!creating" name="arrow" :size="19" />
          </button>
        </div>

        <button
          class="options-toggle"
          type="button"
          :aria-expanded="mobileOptionsOpen"
          aria-controls="composer-optional-fields"
          @click="mobileOptionsOpen = !mobileOptionsOpen"
        >
          <Icon name="sliders" :size="15" />
          <span class="options-toggle-label">自定义后缀、到期与分组</span>
          <span v-if="filledOptionsCount" class="options-badge">已设 {{ filledOptionsCount }} 项</span>
          <Icon :name="mobileOptionsOpen ? 'up' : 'down'" :size="15" class="options-chevron" />
        </button>

        <div id="composer-optional-fields" class="optional-row" :class="{ open: mobileOptionsOpen }">
          <div class="field suffix-field">
            <label for="custom-code">
              自定义后缀
              <span class="field-optional">选填</span>
            </label>
            <div class="control code-control">
              <span class="code-slash" aria-hidden="true">/</span>
              <input
                id="custom-code"
                v-model="customCode"
                name="customCode"
                type="text"
                maxlength="16"
                autocomplete="off"
                autocapitalize="off"
                spellcheck="false"
                placeholder="例如 spring-sale"
                @input="clearFeedback"
              >
            </div>
          </div>

          <div class="field expiry-field">
            <label for="expiry-time">
              到期时间
              <span class="field-optional">选填</span>
            </label>
            <div class="control">
              <input
                id="expiry-time"
                v-model="expiresAt"
                name="expiresAt"
                type="datetime-local"
                @input="clearFeedback"
              >
            </div>
          </div>

          <div class="field group-field">
            <label for="link-group">归入分组 <span class="field-optional">选填</span></label>
            <div class="control select-control">
              <Icon name="folder" :size="17" />
              <select id="link-group" v-model="createGroupId" :title="selectedCreateGroupTitle" @change="clearFeedback">
                <option :value="null">未分组</option>
                <option v-for="group in groups" :key="group.id" :value="group.id">{{ group.name }}</option>
              </select>
              <Icon name="down" :size="15" />
            </div>
          </div>
        </div>

        <p id="composer-hint" class="composer-hint" :class="{ 'hint-open': mobileOptionsOpen }">
          自定义后缀为 3–16 位字母、数字、下划线或连字符；留空自动生成 7 位短码。到期时间留空则永久有效。
        </p>
        <p v-if="formError" class="composer-error" role="alert">
          <Icon name="alert" :size="17" />
          <span>{{ formError }}</span>
        </p>
      </form>

      <div v-if="createdLink" class="creation-result" role="status" aria-live="polite">
        <span class="result-icon" aria-hidden="true"><Icon name="check" :size="18" /></span>
        <div class="result-text">
          <span class="result-label">短链已生成</span>
          <a class="result-url" :href="createdLink.shortUrl" target="_blank" rel="noopener noreferrer">
            {{ createdLink.shortUrl }}
            <Icon name="external" :size="15" />
          </a>
        </div>
        <button class="result-copy" type="button" @click="copy(createdLink.shortUrl, 'created')">
          <Icon :name="copiedKey === 'created' ? 'check' : 'copy'" :size="17" />
          {{ copiedKey === 'created' ? '已复制' : '复制短链' }}
        </button>
        <button class="icon-button result-close" type="button" aria-label="关闭生成结果" title="关闭"
          @click="clearFeedback">
          <Icon name="close" :size="18" />
        </button>
      </div>
    </section>

    <section v-if="batchResult" class="batch-result" aria-labelledby="batch-result-title">
      <div class="batch-result-head">
        <span class="batch-result-mark"><Icon name="check" :size="18" /></span>
        <div>
          <h2 id="batch-result-title">已生成 {{ formatCount(batchResult.createdCount) }} 条短链接</h2>
          <p>已加入列表。可以逐条复制，或关闭结果继续管理链接。</p>
        </div>
        <button class="icon-button result-close" type="button" aria-label="关闭批量结果" title="关闭"
          @click="clearBatchResult">
          <Icon name="close" :size="18" />
        </button>
      </div>
      <ul class="batch-result-list">
        <li v-for="item in batchResult.links" :key="item.id">
          <a :href="item.shortUrl" target="_blank" rel="noopener noreferrer">{{ item.shortCode }}</a>
          <span :title="item.originalUrl">{{ displayOriginalUrl(item) }}</span>
          <button class="icon-button batch-result-copy" type="button" :aria-label="`复制 ${item.shortCode} 的短链接`"
            :title="`复制 ${item.shortCode}`" @click="copy(item.shortUrl, `batch-${item.id}`)">
            <Icon :name="copiedKey === `batch-${item.id}` ? 'check' : 'copy'" :size="16" />
          </button>
        </li>
      </ul>
    </section>

    <section class="links-section" aria-labelledby="list-title">
      <div class="section-top">
        <div class="section-title-group">
          <h2 id="list-title">我的链接</h2>
          <span v-if="links.length" class="section-total">共 {{ formatCount(groupScopedLinks.length) }} 条</span>
          <span v-if="activeGroup" class="active-group-tag" :title="activeGroup.name">
            <Icon name="folder" :size="13" />
            <span class="group-name-text">{{ activeGroup.name }}</span>
          </span>
        </div>

        <div class="section-tools">
          <label class="search-box">
            <Icon name="search" :size="18" />
            <input id="link-search" v-model="query" type="search" placeholder="搜索备注、短链或原网址" aria-label="搜索短链接"
              autocomplete="off">
            <button v-if="query" class="search-clear" type="button" aria-label="清空搜索" title="清空搜索"
              @click="clearSearch">
              <Icon name="close" :size="16" />
            </button>
          </label>
          <button class="icon-button refresh-button" type="button" :disabled="loading"
            aria-label="刷新链接列表" title="刷新" @click="reload">
            <Icon name="refresh" :size="19" :class="{ rotating: loading }" />
          </button>
        </div>
      </div>

      <div class="filter-row" role="group" aria-label="按状态筛选">
        <button
          v-for="option in statusOptions"
          :key="option.value"
          class="filter-chip"
          :class="{ active: statusFilter === option.value }"
          type="button"
          :aria-pressed="statusFilter === option.value"
          @click="setFilter(option.value)"
        >
          {{ option.label }}
          <span class="chip-count">{{ formatCount(filterCount(option.value)) }}</span>
        </button>
        <label class="group-filter">
          <Icon name="folder" :size="15" />
          <span>分组</span>
          <select v-model="groupFilterId" :title="selectedFilterGroupTitle" aria-label="按分组筛选">
            <option :value="null">全部分组</option>
            <option v-for="group in groups" :key="group.id" :value="group.id">
              {{ group.name }}（{{ group.linkCount }}）
            </option>
          </select>
          <Icon name="down" :size="13" />
        </label>
        <span v-if="loading && links.length" class="refreshing" role="status">正在刷新…</span>
      </div>

      <div v-if="listError && links.length" class="inline-alert" role="alert">
        <Icon name="alert" :size="18" />
        <p>{{ listError }}</p>
        <button class="text-action" type="button" @click="reload">再试一次</button>
      </div>

      <div v-if="isInitialLoading" class="skeleton-sheet" role="status" aria-label="正在加载短链接列表">
        <span class="sr-only">正在加载短链接列表…</span>
        <div v-for="index in 4" :key="index" class="skeleton-record" aria-hidden="true">
          <div class="skeleton-record-main">
            <span class="skeleton skeleton-line skeleton-short"></span>
            <span class="skeleton skeleton-line skeleton-original"></span>
          </div>
          <div class="skeleton-record-meta">
            <span class="skeleton skeleton-pill"></span>
            <span class="skeleton skeleton-line skeleton-small"></span>
            <span class="skeleton skeleton-line skeleton-small"></span>
          </div>
        </div>
      </div>

      <div v-else-if="!links.length && listError" class="list-state" role="alert">
        <div class="state-icon state-icon-error"><Icon name="alert" :size="28" /></div>
        <h3>链接列表没有加载出来</h3>
        <p>{{ listError }}</p>
        <button class="secondary-button" type="button" @click="reload">
          <Icon name="refresh" :size="17" />
          重新加载
        </button>
      </div>

      <div v-else-if="!links.length" class="list-state list-state-empty">
        <div class="state-icon"><Icon name="inbox" :size="30" /></div>
        <h3>还没有短链接</h3>
        <p>从上面的地址栏开始，生成第一条可分享的短链。</p>
        <button class="secondary-button" type="button" @click="focusComposer">
          填写原网址
          <Icon name="arrow" :size="17" />
        </button>
      </div>

      <template v-else>
        <div v-if="visibleLinks.length" class="links-results" :aria-busy="loading">
          <div class="table-shell">
            <table class="link-table">
              <caption class="sr-only">我的短链接，包含状态、累计点击与有效期</caption>
              <thead>
                <tr>
                  <th scope="col">短链接</th>
                  <th scope="col">备注 / 原网址</th>
                  <th scope="col">状态</th>
                  <th scope="col" class="visits-col">点击</th>
                  <th scope="col">最近访问</th>
                  <th scope="col">到期 / 创建</th>
                  <th scope="col" class="actions-col"><span class="sr-only">操作</span></th>
                </tr>
              </thead>
              <tbody>
                <tr
                  v-for="link in visibleLinks"
                  :key="link.id"
                  class="link-row"
                  :class="`row-${getLinkStatus(link, now)}`"
                >
                  <td class="cell-short">
                    <a class="short-link" :href="link.shortUrl" :title="`打开 ${link.shortUrl}`" target="_blank"
                      rel="noopener noreferrer">
                      <span class="short-link-text">{{ displayShortUrl(link) }}</span>
                      <Icon name="arrow-up-right" :size="14" />
                    </a>
                  </td>
                  <td class="cell-original">
                    <button v-if="link.remark" class="text-button remark-trigger" type="button"
                      :title="link.remark" :aria-label="`查看或编辑备注：${link.remark}`"
                      :disabled="updating.has(link.id) || moving.has(link.id) || deleting.has(link.id)"
                      @click="openRemark(link)">
                      <span>{{ link.remark }}</span><Icon name="edit" :size="14" />
                    </button>
                    <a class="original-link" :href="link.originalUrl" :title="link.originalUrl" target="_blank"
                      rel="noopener noreferrer">{{ displayOriginalUrl(link) }}</a>
                    <button v-if="!link.remark" class="text-button remark-add" type="button"
                      :disabled="updating.has(link.id) || moving.has(link.id) || deleting.has(link.id)"
                      @click="openRemark(link)">添加备注</button>
                    <span class="row-group" :title="groupName(link.groupId)">
                      <Icon name="folder" :size="12" />
                      <span class="group-name-text">{{ groupName(link.groupId) }}</span>
                    </span>
                  </td>
                  <td>
                    <span class="status-pill" :class="`status-${getLinkStatus(link, now)}`">
                      <span class="status-dot" aria-hidden="true"></span>
                      {{ statusLabels[getLinkStatus(link, now)] }}
                    </span>
                  </td>
                  <td class="visits-cell">
                    <button class="visits-button" type="button"
                      :aria-label="`查看 ${link.shortCode} 的访问分析，累计 ${link.clickCount} 次点击`"
                      :title="`查看 ${link.shortCode} 的访问分析`" @click="emit('analytics', link.id)">
                      <strong>{{ formatCount(link.clickCount) }}</strong>
                      <Icon name="chevron-right" :size="15" />
                    </button>
                  </td>
                  <td class="cell-secondary">
                    <span :title="link.lastAccessedAt ? formatDateTime(link.lastAccessedAt) : '还没有访问记录'">
                      {{ formatRelativeTime(link.lastAccessedAt, now) }}
                    </span>
                  </td>
                  <td class="cell-dates">
                    <span class="date-main">{{ link.expiresAt ? formatDateTime(link.expiresAt) : '永久有效' }}</span>
                    <span class="date-sub">创建 {{ formatDate(link.createdAt) }}</span>
                  </td>
                  <td class="actions-cell">
                    <div class="table-actions">
                      <button
                        class="row-copy-btn"
                        :class="{ copied: copiedKey === `link-${link.id}` }"
                        type="button"
                        :aria-label="`复制 ${link.shortCode} 的短链接`"
                        :title="`复制 ${link.shortCode} 的短链接`"
                        @click="copyLink(link)"
                      >
                        <Icon :name="copiedKey === `link-${link.id}` ? 'check' : 'copy'" :size="15" />
                        <span>{{ copiedKey === `link-${link.id}` ? '已复制' : '复制' }}</span>
                      </button>
                      <span class="action-divider" aria-hidden="true"></span>
                      <button class="row-action" type="button" :disabled="moving.has(link.id)"
                        :aria-label="`移动 ${link.shortCode} 到其他分组`" :title="`移动 ${link.shortCode}`"
                        @click="askMove(link)">
                        <span v-if="moving.has(link.id)" class="spinner spinner-small-dark" aria-hidden="true"></span>
                        <Icon v-else name="folder" :size="17" />
                      </button>
                      <button class="row-action" type="button" :disabled="updating.has(link.id)"
                        :aria-label="`${link.enabled ? '停用' : '启用'} ${link.shortCode}`"
                        :title="`${link.enabled ? '停用' : '启用'} ${link.shortCode}`" @click="toggle(link)">
                        <span v-if="updating.has(link.id)" class="spinner spinner-small-dark" aria-hidden="true"></span>
                        <Icon v-else name="power" :size="17" />
                      </button>
                      <button class="row-action danger" type="button" :aria-label="`删除 ${link.shortCode}`"
                        :title="`删除 ${link.shortCode}`" @click="askDelete(link)">
                        <Icon name="trash" :size="17" />
                      </button>
                    </div>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>

          <div class="record-sheet">
            <ul class="record-list" aria-label="短链接列表">
              <li
                v-for="link in visibleLinks"
                :key="link.id"
                class="record-row"
                :class="`row-${getLinkStatus(link, now)}`"
              >
                <button v-if="link.remark" class="text-button remark-trigger" type="button"
                  :title="link.remark" :aria-label="`查看或编辑备注：${link.remark}`"
                  :disabled="updating.has(link.id) || moving.has(link.id) || deleting.has(link.id)"
                  @click="openRemark(link)">
                  <span>{{ link.remark }}</span><Icon name="edit" :size="14" />
                </button>
                <div class="record-head">
                  <a class="record-short" :href="link.shortUrl" :title="`打开 ${link.shortUrl}`" target="_blank"
                    rel="noopener noreferrer">
                    <span class="record-short-text">{{ displayShortUrl(link) }}</span>
                    <Icon name="arrow-up-right" :size="15" />
                  </a>
                  <span class="status-pill" :class="`status-${getLinkStatus(link, now)}`">
                    <span class="status-dot" aria-hidden="true"></span>
                    {{ statusLabels[getLinkStatus(link, now)] }}
                  </span>
                </div>
                <p class="record-original" :title="link.originalUrl">{{ displayOriginalUrl(link) }}</p>
                <button v-if="!link.remark" class="text-button remark-add" type="button"
                  :disabled="updating.has(link.id) || moving.has(link.id) || deleting.has(link.id)"
                  @click="openRemark(link)">添加备注</button>
                <span class="record-group" :title="groupName(link.groupId)">
                  <Icon name="folder" :size="13" />
                  <span class="group-name-text">{{ groupName(link.groupId) }}</span>
                </span>

                <dl class="record-metrics">
                  <div>
                    <dt>累计点击</dt>
                    <dd>
                      <button class="record-visits" type="button"
                        :aria-label="`查看 ${link.shortCode} 的访问分析，累计 ${link.clickCount} 次点击`"
                        @click="emit('analytics', link.id)">
                        {{ formatCount(link.clickCount) }}
                        <Icon name="chevron-right" :size="14" />
                      </button>
                    </dd>
                  </div>
                  <div>
                    <dt>最近访问</dt>
                    <dd>{{ formatRelativeTime(link.lastAccessedAt, now) }}</dd>
                  </div>
                  <div>
                    <dt>{{ link.expiresAt ? '到期时间' : '有效期' }}</dt>
                    <dd>{{ link.expiresAt ? formatDateTime(link.expiresAt) : '永久有效' }}</dd>
                  </div>
                </dl>

                <div class="record-actions">
                  <div class="record-actions-primary">
                    <button
                      class="record-action record-copy"
                      :class="{ copied: copiedKey === `link-${link.id}` }"
                      type="button"
                      :aria-label="`复制 ${link.shortCode} 的短链接`"
                      @click="copyLink(link)"
                    >
                      <Icon :name="copiedKey === `link-${link.id}` ? 'check' : 'copy'" :size="17" />
                      {{ copiedKey === `link-${link.id}` ? '已复制' : '复制短链' }}
                    </button>
                    <button class="record-action record-analytics" type="button"
                      :aria-label="`查看 ${link.shortCode} 的访问分析`" @click="emit('analytics', link.id)">
                      <Icon name="analytics" :size="17" />分析
                    </button>
                  </div>
                  <div class="record-actions-secondary">
                    <button class="record-action" type="button" :disabled="updating.has(link.id)"
                      :aria-label="`${link.enabled ? '停用' : '启用'} ${link.shortCode}`" @click="toggle(link)">
                      <span v-if="updating.has(link.id)" class="spinner spinner-small-dark" aria-hidden="true"></span>
                      <Icon v-else name="power" :size="16" />{{ link.enabled ? '停用' : '启用' }}
                    </button>
                    <button class="record-action" type="button" :disabled="moving.has(link.id)"
                      :aria-label="`移动 ${link.shortCode} 到其他分组`" @click="askMove(link)">
                      <span v-if="moving.has(link.id)" class="spinner spinner-small-dark" aria-hidden="true"></span>
                      <Icon v-else name="folder" :size="16" />移动
                    </button>
                    <button class="record-action action-danger" type="button"
                      :aria-label="`删除 ${link.shortCode}`" @click="askDelete(link)">
                      <Icon name="trash" :size="16" />删除
                    </button>
                  </div>
                </div>
              </li>
            </ul>
          </div>
        </div>

        <div v-else class="list-state">
          <div class="state-icon"><Icon name="search" :size="28" /></div>
          <h3>{{ activeGroup ? `「${activeGroup.name}」里没有符合条件的链接` : '没有符合条件的链接' }}</h3>
          <p>换个关键词，或清空搜索、分组与状态筛选。</p>
          <button class="secondary-button" type="button" @click="clearAllFilters">清除筛选</button>
        </div>
      </template>
    </section>

    <Transition name="toast">
      <div
        v-if="notice"
        class="toast"
        :class="`toast-${noticeTone}`"
        :role="noticeTone === 'error' ? 'alert' : 'status'"
        :aria-live="noticeTone === 'error' ? 'assertive' : 'polite'"
      >
        <Icon :name="noticeTone === 'error' ? 'alert' : 'check'" :size="18" />
        <span>{{ notice }}</span>
      </div>
    </Transition>

    <dialog ref="remarkDialog" class="confirm-dialog" aria-labelledby="remark-title"
      @close="linkToRemark = null" @cancel="remarkSaving && $event.preventDefault()">
      <form v-if="linkToRemark" class="remark-form" @submit.prevent="submitRemark">
        <h2 id="remark-title">{{ linkToRemark.remark ? '编辑备注' : '添加备注' }}</h2>
        <p>短码 {{ linkToRemark.shortCode }}</p>
        <label for="edit-remark">备注（选填）</label>
        <textarea id="edit-remark" v-model="remarkDraft" rows="4" autofocus :disabled="remarkSaving"
          aria-describedby="edit-remark-limit" @input="remarkError = ''"></textarea>
        <small id="edit-remark-limit" :class="{ 'remark-limit-error': remarkLength(remarkDraft) > MAX_REMARK_LENGTH }">
          {{ remarkLength(remarkDraft) }} / {{ MAX_REMARK_LENGTH }} 字符 · 留空后保存即可清空
        </small>
        <p v-if="remarkError" class="remark-limit-error" role="alert">{{ remarkError }}</p>
        <div class="dialog-actions">
          <button class="secondary-button" type="button" :disabled="remarkSaving"
            @click="remarkDialog?.close()">取消</button>
          <button class="primary-button" type="submit"
            :disabled="remarkSaving || remarkLength(remarkDraft) > MAX_REMARK_LENGTH">
            {{ remarkSaving ? '正在保存…' : '保存备注' }}
          </button>
        </div>
      </form>
    </dialog>

    <dialog
      ref="deleteDialog"
      class="confirm-dialog"
      aria-labelledby="delete-title"
      aria-describedby="delete-desc"
      @close="linkToDelete = null"
      @cancel="onDeleteCancel"
      @click.self="closeDeleteDialog"
    >
      <template v-if="linkToDelete">
        <div class="dialog-icon" aria-hidden="true"><Icon name="trash" :size="23" /></div>
        <h2 id="delete-title">删除这条短链接？</h2>
        <p id="delete-desc">短链将停止跳转并移入回收站，之后仍可恢复。只有彻底删除才会清除访问记录。</p>
        <div class="delete-preview">
          <span class="delete-preview-code">{{ linkToDelete.shortCode }}</span>
          <span class="delete-preview-url">{{ displayOriginalUrl(linkToDelete) }}</span>
        </div>
        <div class="dialog-actions">
          <button class="secondary-button" type="button" autofocus :disabled="deletingTarget"
            @click="closeDeleteDialog">保留链接</button>
          <button class="danger-button" type="button" :disabled="deletingTarget" @click="confirmDelete">
            <span v-if="deletingTarget" class="spinner spinner-small" aria-hidden="true"></span>
            {{ deletingTarget ? '正在移入回收站…' : '移入回收站' }}
          </button>
        </div>
      </template>
    </dialog>

    <dialog
      ref="moveDialog"
      class="confirm-dialog move-dialog"
      aria-labelledby="move-title"
      aria-describedby="move-desc"
      @close="linkToMove = null"
      @cancel="movingTarget && $event.preventDefault()"
      @click.self="closeMoveDialog"
    >
      <template v-if="linkToMove">
        <div class="dialog-icon move-icon" aria-hidden="true"><Icon name="folder" :size="23" /></div>
        <h2 id="move-title">移动到分组</h2>
        <p id="move-desc">给短链接换一个分组，不会改变它的短码、状态或访问记录。</p>
        <div class="move-preview">{{ linkToMove.shortCode }} · {{ displayOriginalUrl(linkToMove) }}</div>
        <label class="move-field" for="move-target">
          <span>目标分组</span>
          <select id="move-target" v-model="moveTarget" :title="selectedMoveGroupTitle" :disabled="movingTarget">
            <option :value="null">未分组</option>
            <option v-for="group in groups" :key="group.id" :value="group.id">{{ group.name }}</option>
          </select>
        </label>
        <div class="dialog-actions">
          <button class="secondary-button" type="button" autofocus :disabled="movingTarget" @click="closeMoveDialog">取消</button>
          <button class="primary-button" type="button" :disabled="movingTarget || moveTarget === linkToMove.groupId"
            @click="confirmMove">
            <span v-if="movingTarget" class="spinner spinner-small" aria-hidden="true"></span>
            {{ movingTarget ? '正在移动…' : '确认移动' }}
          </button>
        </div>
      </template>
    </dialog>

    <div v-if="manualUrl" class="manual-backdrop" @click.self="closeManual" @keydown.esc="closeManual">
      <section class="manual-dialog" role="dialog" aria-modal="true" aria-labelledby="manual-title">
        <div class="manual-head">
          <h2 id="manual-title">请手动复制</h2>
          <button class="icon-button" type="button" aria-label="关闭" title="关闭" @click="closeManual">
            <Icon name="close" :size="18" />
          </button>
        </div>
        <p>当前浏览器不允许自动写入剪贴板。短链接已为你选中，按 Ctrl+C 即可复制。</p>
        <input ref="manualInput" class="manual-input" :value="manualUrl" readonly aria-label="待复制的短链接"
          @focus="selectManual" @keydown.esc="closeManual">
        <div class="dialog-actions">
          <button class="secondary-button" type="button" @click="closeManual">关闭</button>
          <button class="primary-button" type="button" @click="selectManual">选中短链接</button>
        </div>
      </section>
    </div>

    <BatchCreateDialog
      v-if="showBatch"
      :groups="groups"
      :default-group-id="groupFilterId ?? createGroupId"
      :busy="creatingBatch"
      :error="batchError"
      @close="showBatch = false"
      @submit="handleBatch"
    />
  </div>
</template>

<style scoped>
.remark-trigger.text-button,
.remark-add.text-button {
  display: flex;
  max-width: 100%;
  min-width: 0;
  justify-self: start;
  text-align: left;
}
.remark-trigger.text-button {
  color: var(--ink);
  gap: 6px;
  font-weight: 700;
}
.remark-trigger > svg {
  flex: none;
  color: var(--muted);
}
.remark-trigger > span {
  display: -webkit-box;
  min-width: 0;
  overflow: hidden;
  overflow-wrap: anywhere;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}
.create-remark-field {
  grid-column: 1;
}
@media (min-width: 761px) {
  .composer-primary-row > .create-button {
    grid-column: 2;
    grid-row: 1;
  }
}
.remark-form {
  display: grid;
  gap: 8px;
}
.remark-form textarea {
  box-sizing: border-box;
  width: 100%;
  border: 1px solid var(--line);
  border-radius: 9px;
  padding: 10px;
  color: var(--ink);
  background: var(--paper);
  font: inherit;
  font-size: 16px;
  resize: vertical;
}
.remark-form .remark-limit-error,
.remark-limit-error {
  color: var(--danger, #a22823);
}
.links-page { display: grid; grid-template-columns: minmax(0, 1fr); gap: 24px; min-width: 0; }
.page-heading h1 { margin: 0; font-size: clamp(28px, 3.2vw, 34px); font-weight: 680; line-height: 1.18; letter-spacing: -0.04em; color: var(--ink); }
.page-heading p { margin: 6px 0 0; color: var(--ink-2); font-size: 14px; line-height: 1.6; }

.composer {
  min-width: 0;
  max-width: 100%;
  padding: clamp(20px, 2.3vw, 26px);
  background: var(--paper);
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  box-shadow: 0 22px 42px -38px rgb(16 43 38 / 0.42);
}
.composer-intro { display: flex; align-items: center; justify-content: space-between; gap: 18px; min-width: 0; margin-bottom: 16px; }
.composer-intro > div:first-child { min-width: 0; }
.composer h2, .section-top h2 { margin: 0; color: var(--ink); font-size: 18px; font-weight: 680; line-height: 1.35; letter-spacing: -0.02em; }
.composer-intro p { margin: 4px 0 0; color: var(--ink-2); font-size: 13px; line-height: 1.55; }
.composer-tools { display: flex; align-items: center; flex: none; gap: 16px; }
.batch-trigger { min-height: 38px; padding-inline: 12px; background: #f8faf5; }
.composer-motif { flex: none; width: 66px; height: auto; }

.composer-form { display: grid; grid-template-columns: minmax(0, 1fr); gap: 13px; min-width: 0; }
.composer-primary-row { display: grid; grid-template-columns: minmax(0, 1fr) auto; gap: 10px; align-items: end; min-width: 0; }
.field { display: grid; grid-template-columns: minmax(0, 1fr); gap: 6px; min-width: 0; }
.field label { display: flex; align-items: baseline; gap: 7px; color: var(--ink); font-size: 13px; font-weight: 630; line-height: 1.35; }
.field-optional { color: var(--muted); font-size: 12px; font-weight: 450; }
.control {
  display: flex;
  align-items: center;
  min-width: 0;
  max-width: 100%;
  min-height: 44px;
  color: var(--ink-2);
  background: #fff;
  border: 1px solid #bdcbc4;
  border-radius: 10px;
  transition: border-color 150ms ease, box-shadow 150ms ease;
}
.control:focus-within { border-color: var(--pine-700); box-shadow: 0 0 0 3px rgb(26 84 71 / 0.14); }
.control input {
  width: 100%;
  min-width: 0;
  min-height: 42px;
  padding: 0 11px;
  color: var(--ink);
  font: inherit;
  font-size: 15px;
  background: transparent;
  border: 0;
  border-radius: inherit;
  outline: none;
}
.control input::placeholder { color: var(--placeholder); opacity: 1; }
.url-control { min-height: 50px; padding-left: 14px; border-color: #a9bdb2; }
.url-control > svg { flex: none; margin-right: 2px; color: var(--pine-700); }
.url-control input { min-height: 48px; font-size: 16px; }
.create-button { min-height: 50px; padding-inline: 22px 18px; font-size: 15px; white-space: nowrap; }
.create-button :deep(svg) { margin-left: 4px; }

.options-toggle {
  display: none;
  align-items: center;
  gap: 7px;
  width: 100%;
  min-width: 0;
  min-height: 44px;
  padding: 6px 12px;
  color: var(--pine-800);
  font-size: 13px;
  font-weight: 580;
  line-height: 1.35;
  text-align: left;
  background: #f5f8f2;
  border: 1px solid var(--line-soft);
  border-radius: 9px;
}
.options-toggle:hover { background: var(--sage-soft); }
.options-toggle-label { min-width: 0; }
.options-badge {
  flex: none;
  padding: 2px 7px;
  color: var(--pine-950);
  font-size: 11px;
  font-weight: 650;
  white-space: nowrap;
  background: var(--lime);
  border-radius: 999px;
}
.options-chevron { flex: none; margin-left: auto; color: var(--muted); }

.optional-row { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr) minmax(0, 0.9fr); gap: 10px; align-items: end; min-width: 0; }
.code-control { padding-left: 11px; color: var(--muted); }
.code-slash { flex: none; font-size: 17px; font-weight: 500; }
.code-control input { padding-left: 4px; }
.expiry-field input { padding-inline: 11px; font-size: 14px; }
.select-control { gap: 6px; width: 100%; min-width: 0; max-width: 100%; padding: 0 10px 0 11px; overflow: hidden; }
.select-control > svg { flex: none; color: var(--muted); pointer-events: none; }
.select-control select {
  flex: 1 1 0;
  width: 0;
  min-width: 0;
  max-width: 100%;
  min-height: 42px;
  padding: 0 2px;
  overflow: hidden;
  color: var(--ink);
  font: inherit;
  font-size: 14px;
  text-overflow: ellipsis;
  white-space: nowrap;
  background: transparent;
  border: 0;
  outline: none;
  appearance: none;
  cursor: pointer;
}
.composer-hint { margin: -2px 0 0; color: var(--muted); font-size: 12px; line-height: 1.55; }
.composer-error { display: flex; align-items: flex-start; gap: 8px; margin: -4px 0 0; color: #8a2a20; font-size: 13px; font-weight: 530; line-height: 1.55; }
.composer-error :deep(svg) { flex: none; margin-top: 1px; }

.creation-result {
  display: flex;
  align-items: center;
  gap: 11px;
  margin-top: 16px;
  padding: 11px 12px 11px 14px;
  color: var(--pine-900);
  background: #eef5dc;
  border: 1px solid #cddd9e;
  border-radius: 11px;
}
.result-icon { display: inline-grid; place-items: center; flex: none; width: 29px; height: 29px; color: var(--pine-950); background: var(--lime); border-radius: 50%; }
.result-text { display: grid; flex: 1; gap: 1px; min-width: 0; }
.result-label { color: #435733; font-size: 11px; font-weight: 640; }
.result-url { display: inline-flex; align-items: center; gap: 5px; width: fit-content; max-width: 100%; color: var(--pine-900); font-size: 14px; font-weight: 660; text-decoration: underline; text-decoration-color: #9bb673; text-underline-offset: 3px; overflow-wrap: anywhere; }
.result-url:hover { color: var(--orange-text); }
.result-copy {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  min-height: 38px;
  padding: 0 14px;
  color: #f6f9ef;
  font-size: 13px;
  font-weight: 640;
  white-space: nowrap;
  background: var(--pine-900);
  border: 1px solid var(--pine-900);
  border-radius: 9px;
  transition: background-color 140ms ease;
}
.result-copy:hover { background: var(--pine-800); }
.result-close { flex: none; width: 38px; height: 38px; background: transparent; border-color: transparent; }

.batch-result { display: grid; grid-template-columns: minmax(0, 1fr); gap: 12px; min-width: 0; padding: 17px 18px 15px; background: var(--paper); border: 1px solid var(--line); border-radius: var(--radius-card); box-shadow: 0 19px 40px -38px rgb(16 43 38 / 0.38); }
.batch-result-head { display: flex; align-items: flex-start; gap: 10px; min-width: 0; }
.batch-result-mark { display: inline-grid; place-items: center; flex: none; width: 31px; height: 31px; color: var(--pine-900); background: var(--lime); border-radius: 50%; }
.batch-result-head > div { flex: 1; min-width: 0; }
.batch-result-head h2 { margin: 1px 0 0; color: var(--ink); font-size: 15px; font-weight: 670; letter-spacing: -0.015em; }
.batch-result-head p { margin: 3px 0 0; color: var(--ink-2); font-size: 12px; line-height: 1.55; }
.batch-result-list { display: grid; grid-template-columns: minmax(0, 1fr); gap: 0; max-height: 198px; margin: 0; padding: 0; overflow: auto; list-style: none; background: #f8faf5; border: 1px solid var(--line-soft); border-radius: 9px; }
.batch-result-list li { display: flex; align-items: center; gap: 10px; min-width: 0; min-height: 38px; padding: 3px 5px 3px 12px; border-bottom: 1px solid var(--line-soft); }
.batch-result-list li:last-child { border-bottom: 0; }
.batch-result-list a { flex: none; color: var(--pine-900); font-size: 12px; font-weight: 660; text-decoration: underline; text-decoration-color: #b0c3b7; text-underline-offset: 3px; }
.batch-result-list li > span { flex: 1; min-width: 0; overflow: hidden; color: var(--ink-2); font-size: 12px; text-overflow: ellipsis; white-space: nowrap; }
.batch-result-copy { flex: none; width: 32px; height: 32px; }

.links-section { display: grid; grid-template-columns: minmax(0, 1fr); gap: 14px; min-width: 0; }
.section-top { display: flex; align-items: center; justify-content: space-between; gap: 14px; flex-wrap: wrap; min-width: 0; max-width: 100%; }
.section-title-group { display: flex; align-items: center; gap: 8px 10px; flex-wrap: wrap; min-width: 0; max-width: 100%; }
.section-total { color: var(--muted); font-size: 13px; white-space: nowrap; }
.section-tools { display: flex; align-items: center; gap: 7px; min-width: 0; margin-left: auto; }
.search-box { position: relative; display: flex; align-items: center; width: clamp(220px, 24vw, 286px); min-width: 0; max-width: 100%; min-height: 41px; color: var(--muted); background: var(--paper); border: 1px solid var(--line); border-radius: 9px; transition: border-color 150ms ease, box-shadow 150ms ease; }
.search-box:focus-within { border-color: var(--pine-700); box-shadow: 0 0 0 3px rgb(26 84 71 / 0.12); }
.search-box > svg { flex: none; margin-left: 12px; }
.search-box input { flex: 1; min-width: 0; height: 39px; padding: 0 7px; color: var(--ink); font: inherit; font-size: 14px; background: transparent; border: 0; outline: none; }
.search-box input::placeholder { color: var(--placeholder); opacity: 1; }
.search-box input::-webkit-search-cancel-button { display: none; }
.search-clear { display: inline-grid; place-items: center; flex: none; width: 31px; height: 31px; margin-right: 4px; padding: 0; color: var(--ink-2); background: transparent; border: 0; border-radius: 7px; cursor: pointer; }
.search-clear:hover { background: var(--sage-soft); }
.refresh-button { flex: none; width: 41px; height: 41px; background: var(--paper); border-color: var(--line); }
.rotating { animation: spin 0.9s linear infinite; }
.filter-row { display: flex; align-items: center; gap: 7px; flex-wrap: wrap; min-width: 0; max-width: 100%; }
.filter-chip { display: inline-flex; align-items: center; gap: 7px; min-height: 36px; padding: 0 12px; color: var(--ink-2); font: inherit; font-size: 13px; font-weight: 560; background: transparent; border: 1px solid transparent; border-radius: 8px; cursor: pointer; transition: background-color 140ms ease, color 140ms ease; }
.filter-chip:hover { background: var(--sage-soft); }
.filter-chip.active { color: var(--pine-950); font-weight: 660; background: var(--paper); border-color: var(--line); }
.chip-count { display: inline-grid; place-items: center; min-width: 20px; height: 20px; padding: 0 5px; color: var(--ink-2); font-size: 11px; font-variant-numeric: tabular-nums; font-weight: 620; background: #e5ebe1; border-radius: 6px; }
.filter-chip.active .chip-count { color: #f6f8ef; background: var(--pine-800); }
.group-name-text { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.active-group-tag { display: inline-flex; align-items: center; gap: 4px; min-width: 0; max-width: min(100%, 360px); min-height: 24px; padding: 0 8px; color: var(--pine-800); font-size: 11px; font-weight: 600; background: var(--sage-soft); border: 1px solid #d2e0d7; border-radius: 6px; }
.active-group-tag :deep(svg) { flex: none; }
.group-filter {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  min-width: 0;
  max-width: min(100%, 280px);
  min-height: 36px;
  margin-left: 5px;
  padding: 0 8px 0 10px;
  overflow: hidden;
  color: var(--ink-2);
  font-size: 12px;
  background: transparent;
  border: 1px solid var(--line);
  border-radius: 8px;
}
.group-filter > svg { color: var(--muted); flex: none; pointer-events: none; }
.group-filter > span { flex: none; color: var(--muted); font-size: 11px; white-space: nowrap; }
.group-filter select {
  flex: 1 1 auto;
  min-width: 0;
  max-width: 196px;
  min-height: 32px;
  padding: 0;
  overflow: hidden;
  color: var(--ink);
  font: inherit;
  font-size: 12px;
  font-weight: 560;
  text-overflow: ellipsis;
  white-space: nowrap;
  background: transparent;
  border: 0;
  outline: none;
  appearance: none;
  cursor: pointer;
}
.group-filter:focus-within { border-color: var(--pine-700); box-shadow: 0 0 0 3px rgb(26 84 71 / 0.12); }
.refreshing { margin-left: 4px; color: var(--muted); font-size: 12px; }

.inline-alert { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; padding: 10px 13px; color: #7e231c; font-size: 13px; line-height: 1.55; background: #fff4ef; border: 1px solid #f0c7b9; border-radius: 9px; }
.inline-alert p { flex: 1; min-width: 150px; margin: 0; }
.inline-alert > svg { flex: none; }
.text-action { min-height: 32px; padding: 0 4px; color: #7e231c; font: inherit; font-weight: 640; text-decoration: underline; text-underline-offset: 3px; background: transparent; border: 0; border-radius: 5px; cursor: pointer; }

.skeleton-sheet { overflow: hidden; background: var(--paper); border: 1px solid var(--line); border-radius: var(--radius-sheet); }
.skeleton-record { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 18px 24px; min-height: 80px; padding: 18px 22px; border-bottom: 1px solid var(--line-soft); }
.skeleton-record:last-child { border-bottom: 0; }
.skeleton-record-main { display: grid; flex: 1 1 320px; gap: 11px; min-width: 0; }
.skeleton-record-meta { display: flex; align-items: center; gap: 24px; flex: 0 1 auto; }
.skeleton { display: block; background: #e7ede6; border-radius: 6px; animation: skeleton-pulse 1.4s ease-in-out infinite; }
.skeleton-line { height: 11px; }
.skeleton-short { width: min(62%, 220px); height: 14px; }
.skeleton-original { width: min(88%, 360px); }
.skeleton-small { width: 72px; }
.skeleton-pill { width: 68px; height: 24px; border-radius: 20px; }
.skeleton-record:nth-child(2) .skeleton-short { width: 38%; }
.skeleton-record:nth-child(2) .skeleton-original { width: 74%; }
.skeleton-record:nth-child(3) .skeleton-short { width: 50%; }
.skeleton-record:nth-child(3) .skeleton-original { width: 82%; }
.skeleton-record:nth-child(4) .skeleton-short { width: 44%; }
.skeleton-record:nth-child(4) .skeleton-original { width: 68%; }

.list-state { display: flex; flex-direction: column; align-items: center; min-width: 0; max-width: 100%; padding: 48px 24px 52px; text-align: center; background: var(--paper); border: 1px solid var(--line); border-radius: var(--radius-sheet); }
.state-icon { display: inline-grid; place-items: center; width: 60px; height: 60px; margin-bottom: 17px; color: var(--pine-700); background: var(--sage-soft); border: 1px solid #d1e0d6; border-radius: 17px; }
.state-icon-error { color: #8f382a; background: #fff0eb; border-color: #f0d2c7; }
.list-state h3 { max-width: 100%; margin: 0; color: var(--ink); font-size: 18px; font-weight: 660; letter-spacing: -0.02em; overflow-wrap: anywhere; }
.list-state p { max-width: 380px; margin: 8px 0 21px; color: var(--ink-2); font-size: 14px; line-height: 1.7; }

.links-results { min-width: 0; max-width: 100%; }
.table-shell { display: block; overflow-x: auto; background: var(--paper); border: 1px solid var(--line); border-radius: var(--radius-sheet); scrollbar-color: #b8c7bd transparent; scrollbar-width: thin; }
.link-table { width: 100%; min-width: 980px; border-collapse: collapse; table-layout: fixed; text-align: left; }
.link-table th { padding: 12px 11px; color: var(--muted); font-size: 11px; font-weight: 650; letter-spacing: 0.035em; white-space: nowrap; background: #fafbf8; border-bottom: 1px solid var(--line); }
.link-table th:first-child, .link-table td:first-child { padding-left: 20px; width: 206px; }
.link-table th:nth-child(2) { width: auto; }
.link-table th:nth-child(3) { width: 92px; }
.link-table th.visits-col { width: 72px; }
.link-table th:nth-child(5) { width: 88px; }
.link-table th:nth-child(6) { width: 140px; }
.link-table th.actions-col { width: 196px; padding-right: 12px; }
.link-table td { padding: 14px 11px; vertical-align: middle; border-bottom: 1px solid var(--line-soft); }
.link-row:last-child td { border-bottom: 0; }
.link-row:hover td { background: #f8fbf5; }
.link-row.row-inactive td { background: #f9faf8; }
.link-row.row-inactive:hover td { background: #f4f7f3; }
.link-row.row-inactive .short-link { color: #465b53; }
.link-row.row-expired td { background: #fffdf8; }
.link-row.row-expired:hover td { background: #fdf8ed; }
.link-row.row-expired td:first-child { box-shadow: inset 3px 0 0 #d5913e; }
.link-row.row-expired .short-link { color: #5b4830; }

.cell-short { min-width: 0; }
.short-link { display: inline-flex; align-items: center; gap: 4px; max-width: 100%; color: var(--pine-900); font-size: 13px; font-weight: 680; line-height: 1.45; text-decoration: none; white-space: nowrap; }
.short-link-text { min-width: 0; overflow: hidden; text-overflow: ellipsis; }
.short-link :deep(svg) { flex: none; color: var(--muted); }
.short-link:hover, .original-link:hover { color: var(--orange-text); text-decoration: underline; text-underline-offset: 3px; }
.cell-original { min-width: 0; }
.original-link {
  display: -webkit-box;
  overflow: hidden;
  color: var(--ink-2);
  font-size: 13px;
  line-height: 1.45;
  text-decoration: none;
  overflow-wrap: anywhere;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}
.row-group { display: inline-flex; align-items: center; gap: 3px; min-width: 0; max-width: 100%; margin-top: 4px; overflow: hidden; color: var(--muted); font-size: 11px; line-height: 1.35; }
.row-group :deep(svg) { flex: none; }
.visits-button { display: inline-flex; align-items: center; gap: 2px; min-height: 36px; margin-left: -4px; padding: 0 4px; color: var(--ink); font: inherit; font-size: 14px; font-variant-numeric: tabular-nums; background: transparent; border: 0; border-radius: 7px; cursor: pointer; }
.visits-button strong { font-weight: 690; }
.visits-button :deep(svg) { color: var(--muted); }
.visits-button:hover { color: var(--pine-900); background: var(--sage-soft); }
.cell-secondary { color: var(--ink-2); font-size: 12px; line-height: 1.5; white-space: nowrap; }
.cell-dates { display: grid; gap: 3px; }
.date-main { color: var(--ink); font-size: 12px; font-variant-numeric: tabular-nums; line-height: 1.45; white-space: nowrap; }
.date-sub { color: var(--muted); font-size: 11px; font-variant-numeric: tabular-nums; line-height: 1.4; white-space: nowrap; }
.actions-cell { padding-right: 12px !important; }
.table-actions { display: flex; align-items: center; justify-content: flex-end; gap: 3px; }
.row-copy-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  min-height: 32px;
  padding: 0 10px;
  color: var(--pine-900);
  font: inherit;
  font-size: 12px;
  font-weight: 640;
  white-space: nowrap;
  background: #edf4ee;
  border: 1px solid #c7d9cc;
  border-radius: 8px;
  cursor: pointer;
  transition: color 140ms ease, background-color 140ms ease, border-color 140ms ease;
}
.row-copy-btn:hover { color: #f6f9ef; background: var(--pine-900); border-color: var(--pine-900); }
.row-copy-btn.copied { color: var(--pine-950); background: var(--lime); border-color: #b7d25b; }
.action-divider { width: 1px; height: 18px; margin: 0 2px; background: var(--line-soft); }
.row-action { display: inline-grid; place-items: center; width: 32px; height: 32px; padding: 0; color: var(--muted); background: transparent; border: 1px solid transparent; border-radius: 8px; cursor: pointer; transition: color 140ms ease, background-color 140ms ease; }
.row-action:hover:not(:disabled) { color: var(--pine-900); background: var(--sage-soft); }
.row-action.danger:hover:not(:disabled) { color: var(--danger); background: #fff0eb; }
.row-action:disabled { cursor: wait; opacity: 0.7; }

.record-sheet { display: none; min-width: 0; max-width: 100%; overflow: hidden; background: var(--paper); border: 1px solid var(--line); border-radius: var(--radius-sheet); }
.record-list { margin: 0; padding: 0; list-style: none; }
.record-row { min-width: 0; padding: 16px 16px 12px; border-bottom: 1px solid var(--line-soft); }
.record-row:last-child { border-bottom: 0; }
.record-row.row-inactive { background: #f9faf8; }
.record-row.row-inactive .record-short { color: #465b53; }
.record-row.row-expired { background: #fffdf8; box-shadow: inset 3px 0 0 #d5913e; }
.record-row.row-expired .record-short { color: #5b4830; }
.record-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; min-width: 0; }
.record-short { display: inline-flex; align-items: center; gap: 4px; min-width: 0; min-height: 44px; color: var(--pine-900); font-size: 15px; font-weight: 680; line-height: 1.4; text-decoration: none; }
.record-short-text { min-width: 0; overflow-wrap: anywhere; }
.record-short :deep(svg) { flex: none; color: var(--muted); }
.record-short:hover { color: var(--orange-text); text-decoration: underline; text-underline-offset: 3px; }
.record-original {
  display: -webkit-box;
  overflow: hidden;
  margin: 2px 0 10px;
  color: var(--ink-2);
  font-size: 13px;
  line-height: 1.5;
  overflow-wrap: anywhere;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}
.record-group { display: inline-flex; align-items: center; gap: 4px; min-width: 0; max-width: 100%; margin: 0 0 10px; padding: 2px 7px; overflow: hidden; color: var(--pine-800); font-size: 11px; font-weight: 560; line-height: 1.5; background: var(--sage-soft); border-radius: 5px; }
.record-group :deep(svg) { flex: none; }
.record-metrics { display: grid; grid-template-columns: 0.72fr 1fr 1.38fr; gap: 10px; margin: 0; padding: 10px 0; border-top: 1px solid var(--line-soft); border-bottom: 1px solid var(--line-soft); }
.record-metrics > div { display: grid; gap: 3px; min-width: 0; }
.record-metrics dt { color: var(--muted); font-size: 11px; line-height: 1.35; }
.record-metrics dd { margin: 0; color: var(--ink); font-size: 12px; font-variant-numeric: tabular-nums; line-height: 1.45; overflow-wrap: anywhere; }
.record-visits { display: inline-flex; align-items: center; justify-content: flex-start; gap: 1px; min-width: 44px; min-height: 44px; margin: -10px -8px; padding: 0 8px; color: var(--pine-900); font: inherit; font-size: 14px; font-weight: 690; background: transparent; border: 0; border-radius: 7px; cursor: pointer; }
.record-visits:hover { background: var(--sage-soft); }

.record-actions { display: grid; gap: 6px; padding-top: 10px; }
.record-actions-primary { display: flex; gap: 8px; }
.record-actions-secondary { display: flex; gap: 4px; border-top: 1px solid var(--line-soft); padding-top: 4px; }
.record-action { display: inline-flex; align-items: center; justify-content: center; gap: 5px; flex: 1 1 0; min-width: 0; min-height: 44px; padding: 0 8px; color: var(--ink-2); font: inherit; font-size: 12px; font-weight: 560; white-space: nowrap; background: transparent; border: 1px solid transparent; border-radius: 9px; cursor: pointer; transition: color 140ms ease, background-color 140ms ease, border-color 140ms ease; }
.record-action:hover:not(:disabled) { color: var(--pine-900); background: var(--sage-soft); }
.record-action:disabled { cursor: wait; opacity: 0.7; }
.record-copy {
  flex: 1.45 1 0;
  color: #f6f9ef;
  font-size: 13px;
  font-weight: 650;
  background: var(--pine-900);
  border-color: var(--pine-900);
}
.record-copy:hover:not(:disabled) { color: #fff; background: var(--pine-800); }
.record-copy.copied { color: var(--pine-950); background: var(--lime); border-color: #b7d25b; }
.record-analytics {
  flex: 1 1 0;
  color: var(--pine-900);
  font-size: 13px;
  font-weight: 620;
  background: var(--paper);
  border-color: var(--line);
}
.record-analytics:hover:not(:disabled) { background: #f1f6ec; border-color: #bfd0c1; }
.record-action.action-danger { color: #8c3428; }
.record-action.action-danger:hover:not(:disabled) { color: var(--danger); background: #fff0eb; }

.toast { position: fixed; z-index: 90; left: 50%; bottom: 26px; display: inline-flex; align-items: center; gap: 9px; max-width: min(440px, calc(100vw - 32px)); padding: 11px 15px; color: #f5f8ef; font-size: 13px; font-weight: 560; line-height: 1.45; background: var(--pine-900); border: 1px solid rgb(255 255 255 / 0.11); border-radius: 10px; box-shadow: 0 15px 30px -12px rgb(12 33 28 / 0.45); transform: translateX(-50%); }
.toast :deep(svg) { flex: none; color: var(--lime); }
.toast-error { background: #74291f; }
.toast-error :deep(svg) { color: #ffd4c3; }
.toast-enter-active, .toast-leave-active { transition: opacity 160ms ease, transform 160ms ease; }
.toast-enter-from, .toast-leave-to { opacity: 0; transform: translate(-50%, 8px); }

.confirm-dialog { width: min(calc(100% - 32px), 438px); margin: auto; padding: 28px 27px 23px; color: var(--ink); background: var(--paper); border: 1px solid var(--line); border-radius: 16px; box-shadow: 0 26px 70px -20px rgb(9 28 23 / 0.45); }
.confirm-dialog::backdrop { background: rgb(7 24 20 / 0.54); backdrop-filter: blur(3px); }
.dialog-icon { display: inline-grid; place-items: center; width: 46px; height: 46px; margin-bottom: 17px; color: #8c3428; background: #fff0ea; border: 1px solid #f1d3c9; border-radius: 13px; }
.confirm-dialog h2 { margin: 0; color: var(--ink); font-size: 21px; font-weight: 680; letter-spacing: -0.025em; }
.confirm-dialog > p { margin: 10px 0 19px; color: var(--ink-2); font-size: 14px; line-height: 1.72; }
.move-icon { color: var(--pine-800); background: var(--sage-soft); border-color: #d2e0d7; }
.move-preview { margin: -5px 0 17px; padding: 9px 11px; overflow: hidden; color: var(--ink-2); font-size: 12px; line-height: 1.55; text-overflow: ellipsis; white-space: nowrap; background: #f6f8f3; border: 1px solid var(--line-soft); border-radius: 8px; }
.move-field { display: grid; grid-template-columns: minmax(0, 1fr); gap: 6px; min-width: 0; color: var(--ink); font-size: 13px; font-weight: 620; }
.move-field select { width: 100%; min-width: 0; max-width: 100%; min-height: 43px; padding: 0 10px; overflow: hidden; color: var(--ink); font: inherit; font-size: 14px; font-weight: 450; text-overflow: ellipsis; white-space: nowrap; background: #fff; border: 1px solid #bdcbc4; border-radius: 9px; outline: none; }
.move-field select:focus { border-color: var(--pine-700); box-shadow: 0 0 0 3px rgb(26 84 71 / 0.14); }
.delete-preview { display: grid; gap: 5px; padding: 11px 13px; background: #f6f8f3; border: 1px solid var(--line-soft); border-radius: 9px; }
.delete-preview-code { color: var(--ink); font-size: 13px; font-weight: 660; overflow-wrap: anywhere; }
.delete-preview-url { display: -webkit-box; overflow: hidden; color: var(--muted); font-size: 12px; line-height: 1.5; overflow-wrap: anywhere; -webkit-box-orient: vertical; -webkit-line-clamp: 2; }
.dialog-actions { display: flex; justify-content: flex-end; flex-wrap: wrap; gap: 9px; margin-top: 24px; }
.dialog-actions .secondary-button, .dialog-actions .danger-button { min-height: 41px; padding-inline: 16px; }

.manual-backdrop { position: fixed; z-index: 100; inset: 0; display: grid; place-items: center; padding: 18px; background: rgb(7 24 20 / 0.54); }
.manual-dialog { width: min(100%, 440px); padding: 22px; background: var(--paper); border: 1px solid var(--line); border-radius: 15px; box-shadow: 0 26px 70px -20px rgb(9 28 23 / 0.45); }
.manual-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.manual-head h2 { margin: 0; font-size: 18px; font-weight: 670; }
.manual-head .icon-button { border: 0; background: transparent; }
.manual-dialog > p { margin: 9px 0 13px; color: var(--ink-2); font-size: 13px; line-height: 1.65; }
.manual-input { width: 100%; min-height: 44px; padding: 0 11px; color: var(--ink); font: inherit; font-size: 14px; background: #f8faf5; border: 1px solid #acc0b4; border-radius: 8px; outline: none; }
.manual-input:focus { border-color: var(--pine-700); box-shadow: 0 0 0 3px rgb(26 84 71 / 0.14); }

@media (max-width: 1040px) {
  .composer-motif { display: none; }
  .optional-row { grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); }
}
@media (max-width: 1330px) {
  .table-shell { display: none; }
  .record-sheet { display: block; }
  .skeleton-record-meta .skeleton-line { display: none; }
}
@media (min-width: 1331px) {
  .record-sheet { display: none; }
}
@media (max-width: 900px) {
  .control { min-height: 46px; }
  .control input, .select-control select { min-height: 44px; }
  .search-box { min-height: 46px; }
  .search-box input { height: 44px; font-size: 16px; }
  .search-clear { width: 44px; height: 44px; margin-right: 1px; }
  .refresh-button { width: 44px; height: 44px; }
  .filter-chip { min-height: 44px; }
  .group-filter { min-height: 44px; margin-left: 0; }
  .group-filter select { min-height: 44px; }
  .batch-trigger { min-height: 44px; }
  .batch-result-copy { width: 44px; height: 44px; }
  .text-action { min-height: 44px; }
  .result-url { align-items: center; min-height: 44px; }
  .result-copy { min-height: 44px; }
  .result-close { width: 44px; height: 44px; }
  .manual-head .icon-button { width: 44px; height: 44px; }
  .dialog-actions .secondary-button, .dialog-actions .danger-button { min-height: 44px; }
  .dialog-actions .primary-button { min-height: 44px; }
  .move-field select { min-height: 44px; font-size: 16px; }
}
@media (max-width: 760px) {
  .links-page { gap: 18px; }
  .page-heading p { display: none; }
  .composer { padding: 16px 15px 15px; }
  .composer-intro { align-items: center; gap: 10px; margin-bottom: 12px; }
  .composer-intro p { display: none; }
  .composer-tools { gap: 0; }
  .composer-primary-row { grid-template-columns: minmax(0, 1fr); gap: 10px; }
  .create-button { width: 100%; justify-content: center; min-height: 48px; }
  .create-button :deep(svg) { margin-left: 6px; }
  .options-toggle { display: inline-flex; }
  .optional-row { display: none; grid-template-columns: minmax(0, 1fr); gap: 12px; padding-top: 2px; }
  .optional-row.open { display: grid; }
  .composer-hint { display: none; }
  .composer-hint.hint-open { display: block; }
  .section-tools { width: 100%; margin-left: 0; }
  .search-box { flex: 1; width: auto; }
  .section-top { align-items: flex-start; }
  .creation-result { flex-wrap: wrap; gap: 9px; }
  .result-text { flex-basis: calc(100% - 44px); }
  .result-copy { margin-left: 40px; }
  .result-close { margin-left: auto; }
  .toast { bottom: calc(82px + env(safe-area-inset-bottom)); }
}
@media (max-width: 520px) {
  .page-heading h1 { font-size: 24px; }
  .composer-form { gap: 10px; }
  .url-control input { font-size: 16px; }
  .record-row { padding: 15px 14px 12px; }
  .record-head { align-items: center; }
  .record-metrics { grid-template-columns: 0.7fr 1fr 1.4fr; gap: 8px; }
  .filter-row { gap: 4px; }
  .filter-chip { padding-inline: 9px; }
  .group-filter { display: flex; flex: 1 1 100%; width: 100%; max-width: 100%; min-width: 0; margin-left: 0; }
  .group-filter select { flex: 1 1 0; width: 0; min-width: 0; max-width: 100%; min-height: 44px; font-size: 14px; }
  .list-state { padding: 34px 16px 38px; }
  .dialog-actions { margin-top: 21px; }
  .confirm-dialog { padding: 24px 21px 20px; }
}
@media (prefers-reduced-motion: reduce) {
  .skeleton, .rotating, .spinner, .spinner-small-dark { animation: none; }
  .skeleton { opacity: 0.6; }
}
</style>
