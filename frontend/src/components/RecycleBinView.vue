<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, reactive, ref } from 'vue'
import { getRecycleBin, purgeAllRecycleBin, purgeLink, restoreLink } from '../api/recycle'
import { getErrorMessage, isUnauthorized } from '../api/request'
import type { ShortLink } from '../types/link'
import { formatCount, formatDateTime } from '../utils/link-format'
import { matchesLinkSearch } from '../utils/link-remark'
import Icon from './Icon.vue'

const emit = defineEmits<{ goLinks: []; expired: [] }>()

const items = ref<ShortLink[]>([])
const loading = ref(true)
const listError = ref('')
const query = ref('')
const busyIds = reactive(new Set<number>())
const purgingAll = ref(false)
const notice = ref('')
const noticeTone = ref<'success' | 'error'>('success')
const purgeDialog = ref<HTMLDialogElement | null>(null)
const emptyDialog = ref<HTMLDialogElement | null>(null)
const itemToPurge = ref<ShortLink | null>(null)
const session = new AbortController()
let loadId = 0
let noticeTimer = 0

const visibleItems = computed(() => {
  const keyword = query.value.trim().toLowerCase()
  if (!keyword) return items.value
  return items.value.filter(item => matchesLinkSearch(item, keyword))
})
const initialLoading = computed(() => loading.value && items.value.length === 0)
const purgeBusy = computed(() => itemToPurge.value ? busyIds.has(itemToPurge.value.id) : false)

function notify(message: string, tone: 'success' | 'error' = 'success') {
  if (session.signal.aborted) return
  window.clearTimeout(noticeTimer)
  noticeTone.value = tone
  notice.value = message
  noticeTimer = window.setTimeout(() => { notice.value = '' }, tone === 'error' ? 5000 : 3200)
}

function handleError(error: unknown, show: (message: string) => void) {
  if (session.signal.aborted) return
  if (isUnauthorized(error)) {
    session.abort()
    emit('expired')
  } else {
    show(getErrorMessage(error))
  }
}

async function reload() {
  const id = ++loadId
  loading.value = true
  listError.value = ''
  try {
    const rows = await getRecycleBin(session.signal)
    if (id !== loadId || session.signal.aborted) return
    items.value = rows
  } catch (error) {
    if (id === loadId) handleError(error, message => { listError.value = message })
  } finally {
    if (id === loadId) loading.value = false
  }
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

async function restore(link: ShortLink) {
  if (busyIds.has(link.id)) return
  busyIds.add(link.id)
  try {
    const restored = await restoreLink(link.id, session.signal)
    if (session.signal.aborted) return
    items.value = items.value.filter(item => item.id !== link.id)
    notify(`已恢复 ${restored.shortCode}，可前往短链接列表查看`)
  } catch (error) {
    handleError(error, message => notify(message, 'error'))
  } finally {
    busyIds.delete(link.id)
  }
}

function askPurge(link: ShortLink) {
  itemToPurge.value = link
  void nextTick(() => {
    if (purgeDialog.value && !purgeDialog.value.open) purgeDialog.value.showModal()
  })
}

function closePurge() {
  if (purgeBusy.value) return
  if (purgeDialog.value?.open) purgeDialog.value.close()
  else itemToPurge.value = null
}

async function confirmPurge() {
  const link = itemToPurge.value
  if (!link || busyIds.has(link.id)) return
  busyIds.add(link.id)
  try {
    await purgeLink(link.id, session.signal)
    if (session.signal.aborted) return
    items.value = items.value.filter(item => item.id !== link.id)
    if (purgeDialog.value?.open) purgeDialog.value.close()
    notify(`已彻底删除 ${link.shortCode}，访问记录同步清除`)
  } catch (error) {
    handleError(error, message => notify(message, 'error'))
  } finally {
    busyIds.delete(link.id)
  }
}

function askEmpty() {
  if (!items.value.length || purgingAll.value) return
  void nextTick(() => {
    if (emptyDialog.value && !emptyDialog.value.open) emptyDialog.value.showModal()
  })
}

function closeEmpty() {
  if (purgingAll.value) return
  if (emptyDialog.value?.open) emptyDialog.value.close()
}

async function confirmEmpty() {
  if (!items.value.length || purgingAll.value) return
  purgingAll.value = true
  try {
    const count = await purgeAllRecycleBin(session.signal)
    if (session.signal.aborted) return
    items.value = []
    query.value = ''
    if (emptyDialog.value?.open) emptyDialog.value.close()
    notify(`已彻底删除 ${formatCount(count)} 条短链接`)
  } catch (error) {
    handleError(error, message => notify(message, 'error'))
  } finally {
    purgingAll.value = false
  }
}

function onDialogCancel(event: Event, busy: boolean) {
  if (busy) event.preventDefault()
}

function clearSearch() {
  query.value = ''
}

onMounted(() => { void reload() })
onUnmounted(() => {
  session.abort()
  window.clearTimeout(noticeTimer)
  if (purgeDialog.value?.open) purgeDialog.value.close()
  if (emptyDialog.value?.open) emptyDialog.value.close()
})
</script>

<template>
  <div class="recycle-page">
    <header class="page-heading row-heading">
      <div>
        <h1>回收站</h1>
        <p>已删除的短链接暂存在这里。可以恢复，也可以在这里彻底清除。</p>
      </div>
      <button class="secondary-button empty-button" type="button" :disabled="loading || purgingAll || !items.length"
        @click="askEmpty">
        <Icon name="trash" :size="17" />
        清空回收站
      </button>
    </header>

    <div class="recycle-note">
      <span class="note-icon"><Icon name="clock" :size="18" /></span>
      <p><strong>删除后可恢复</strong> 回收站中的短链接暂时停止跳转；彻底删除后，链接与访问记录将无法找回。</p>
    </div>

    <section class="recycle-section" aria-labelledby="recycle-list-title">
      <div class="section-top">
        <div class="section-title-group">
          <h2 id="recycle-list-title">已删除的短链接</h2>
          <span v-if="items.length" class="section-total">共 {{ formatCount(items.length) }} 条</span>
        </div>
        <label class="search-box">
          <Icon name="search" :size="18" />
          <input v-model="query" type="search" placeholder="搜索备注、短链或原网址" aria-label="搜索回收站"
            autocomplete="off">
          <button v-if="query" class="search-clear" type="button" aria-label="清空搜索" title="清空搜索"
            @click="clearSearch">
            <Icon name="close" :size="16" />
          </button>
        </label>
      </div>

      <div v-if="listError && items.length" class="inline-alert" role="alert">
        <Icon name="alert" :size="18" />
        <p>{{ listError }}</p>
        <button class="text-action" type="button" @click="reload">再试一次</button>
      </div>

      <div v-if="initialLoading" class="skeleton-sheet" role="status" aria-label="正在加载回收站">
        <span class="sr-only">正在加载回收站…</span>
        <div v-for="index in 3" :key="index" class="skeleton-row" aria-hidden="true">
          <span class="skeleton skeleton-icon"></span>
          <div class="skeleton-main">
            <span class="skeleton skeleton-title"></span>
            <span class="skeleton skeleton-sub"></span>
          </div>
          <span class="skeleton skeleton-action"></span>
        </div>
      </div>

      <div v-else-if="listError && !items.length" class="list-state" role="alert">
        <div class="state-icon state-icon-error"><Icon name="alert" :size="28" /></div>
        <h3>回收站没有加载出来</h3>
        <p>{{ listError }}</p>
        <button class="secondary-button" type="button" @click="reload">
          <Icon name="refresh" :size="17" /> 重新加载
        </button>
      </div>

      <div v-else-if="!items.length" class="list-state">
        <div class="state-icon"><Icon name="inbox" :size="29" /></div>
        <h3>回收站是空的</h3>
        <p>在短链接列表删除的链接会先来到这里，你可以随时恢复，或再决定是否彻底删除。</p>
        <button class="secondary-button" type="button" @click="emit('goLinks')">
          回到短链接 <Icon name="arrow" :size="17" />
        </button>
      </div>

      <div v-else-if="!visibleItems.length" class="list-state">
        <div class="state-icon"><Icon name="search" :size="28" /></div>
        <h3>没有符合条件的链接</h3>
        <p>换个短码或原网址关键词再试试。</p>
        <button class="secondary-button" type="button" @click="clearSearch">清除搜索</button>
      </div>

      <div v-else class="bin-sheet" :aria-busy="loading">
        <ul class="bin-list" aria-label="回收站中的短链接">
          <li v-for="link in visibleItems" :key="link.id" class="bin-row">
            <span class="bin-icon" aria-hidden="true"><Icon name="trash" :size="19" /></span>
            <div class="bin-main">
              <strong v-if="link.remark" class="bin-remark">{{ link.remark }}</strong>
              <span class="bin-short">{{ displayShortUrl(link) }}</span>
              <a class="bin-original" :href="link.originalUrl" :title="link.originalUrl" target="_blank"
                rel="noopener noreferrer"><span class="bin-original-text">{{ displayOriginalUrl(link) }}</span><Icon name="arrow-up-right" :size="12" /></a>
              <div class="bin-meta">
                <span>删除于 {{ formatDateTime(link.deletedAt) }}</span>
                <span>{{ formatCount(link.clickCount) }} 次历史点击</span>
              </div>
            </div>
            <div class="bin-actions">
              <button class="secondary-button restore-button" type="button" :disabled="busyIds.has(link.id)"
                :aria-label="`恢复短链接 ${link.shortCode}`" @click="restore(link)">
                <span v-if="busyIds.has(link.id)" class="spinner spinner-small-dark" aria-hidden="true"></span>
                <Icon v-else name="restore" :size="17" />
                {{ busyIds.has(link.id) ? '处理中…' : '恢复' }}
              </button>
              <button class="text-button purge-button" type="button" :disabled="busyIds.has(link.id)"
                :aria-label="`彻底删除短链接 ${link.shortCode}`" @click="askPurge(link)">
                彻底删除
              </button>
            </div>
          </li>
        </ul>
      </div>
    </section>

    <Transition name="toast">
      <div v-if="notice" class="toast" :class="`toast-${noticeTone}`"
        :role="noticeTone === 'error' ? 'alert' : 'status'" :aria-live="noticeTone === 'error' ? 'assertive' : 'polite'">
        <Icon :name="noticeTone === 'error' ? 'alert' : 'check'" :size="18" />
        <span>{{ notice }}</span>
      </div>
    </Transition>

    <dialog ref="purgeDialog" class="confirm-dialog" aria-labelledby="purge-title" aria-describedby="purge-desc"
      @close="itemToPurge = null" @cancel="onDialogCancel($event, purgeBusy)" @click.self="closePurge">
      <template v-if="itemToPurge">
        <div class="dialog-icon"><Icon name="trash" :size="23" /></div>
        <h2 id="purge-title">彻底删除这条短链接？</h2>
        <p id="purge-desc">短链、全部访问记录和访客统计将永久删除。这个操作无法撤销，也不能再从回收站恢复。</p>
        <div class="delete-preview">
          <span class="delete-preview-code">{{ displayShortUrl(itemToPurge) }}</span>
          <span class="delete-preview-url">{{ displayOriginalUrl(itemToPurge) }}</span>
        </div>
        <div class="dialog-actions">
          <button class="secondary-button" type="button" autofocus :disabled="purgeBusy" @click="closePurge">保留在回收站</button>
          <button class="danger-button" type="button" :disabled="purgeBusy" @click="confirmPurge">
            <span v-if="purgeBusy" class="spinner spinner-small" aria-hidden="true"></span>
            {{ purgeBusy ? '正在删除…' : '确认彻底删除' }}
          </button>
        </div>
      </template>
    </dialog>

    <dialog ref="emptyDialog" class="confirm-dialog" aria-labelledby="empty-title" aria-describedby="empty-desc"
      @cancel="onDialogCancel($event, purgingAll)" @click.self="closeEmpty">
      <div class="dialog-icon"><Icon name="alert" :size="23" /></div>
      <h2 id="empty-title">清空回收站？</h2>
      <p id="empty-desc">将永久删除回收站里的 {{ formatCount(items.length) }} 条短链接及其全部访问记录。这个操作无法撤销。</p>
      <div class="dialog-actions">
        <button class="secondary-button" type="button" autofocus :disabled="purgingAll" @click="closeEmpty">取消</button>
        <button class="danger-button" type="button" :disabled="purgingAll" @click="confirmEmpty">
          <span v-if="purgingAll" class="spinner spinner-small" aria-hidden="true"></span>
          {{ purgingAll ? '正在清空…' : '确认清空' }}
        </button>
      </div>
    </dialog>
  </div>
</template>

<style scoped>
.bin-remark {
  display: block;
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}
.recycle-page { display: grid; grid-template-columns: minmax(0, 1fr); gap: 20px; min-width: 0; }
.row-heading { display: flex; align-items: flex-end; justify-content: space-between; gap: 14px 20px; flex-wrap: wrap; }
.page-heading h1 { margin: 0; color: var(--ink); font-size: clamp(28px, 3.2vw, 34px); font-weight: 680; line-height: 1.18; letter-spacing: -0.04em; }
.page-heading p { margin: 6px 0 0; color: var(--ink-2); font-size: 14px; line-height: 1.6; }
.empty-button { min-height: 40px; color: #8c3428; border-color: #e5cdc3; }
.empty-button:hover:enabled { background: #fff3ed; border-color: #dbb7a9; }

.recycle-note { display: flex; align-items: flex-start; gap: 10px; min-width: 0; max-width: 100%; padding: 12px 15px; color: var(--ink-2); background: #f8faf4; border: 1px solid var(--line); border-radius: 11px; }
.note-icon { display: inline-grid; place-items: center; flex: none; width: 28px; height: 28px; color: var(--pine-700); background: var(--sage-soft); border-radius: 8px; }
.recycle-note p { margin: 1px 0 0; font-size: 13px; line-height: 1.55; }
.recycle-note strong { margin-right: 7px; color: var(--ink); font-weight: 640; }

.recycle-section { display: grid; grid-template-columns: minmax(0, 1fr); gap: 14px; min-width: 0; }
.section-top { display: flex; align-items: center; justify-content: space-between; gap: 12px 20px; flex-wrap: wrap; min-width: 0; }
.section-title-group { display: flex; align-items: baseline; gap: 10px; }
.section-top h2 { margin: 0; color: var(--ink); font-size: 18px; font-weight: 680; line-height: 1.35; letter-spacing: -0.02em; }
.section-total { color: var(--muted); font-size: 13px; }
.search-box { position: relative; display: flex; align-items: center; width: clamp(220px, 24vw, 286px); min-width: 0; max-width: 100%; min-height: 41px; color: var(--muted); background: var(--paper); border: 1px solid var(--line); border-radius: 9px; transition: border-color 150ms ease, box-shadow 150ms ease; }
.search-box:focus-within { border-color: var(--pine-700); box-shadow: 0 0 0 3px rgb(26 84 71 / 0.12); }
.search-box > svg { flex: none; margin-left: 12px; }
.search-box input { flex: 1; min-width: 0; height: 39px; padding: 0 7px; color: var(--ink); font: inherit; font-size: 14px; background: transparent; border: 0; outline: none; }
.search-box input::-webkit-search-cancel-button { display: none; }
.search-clear { display: inline-grid; place-items: center; flex: none; width: 31px; height: 31px; margin-right: 4px; padding: 0; color: var(--ink-2); background: transparent; border: 0; border-radius: 7px; cursor: pointer; }
.search-clear:hover { background: var(--sage-soft); }

.inline-alert { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; padding: 10px 13px; color: #7e231c; font-size: 13px; line-height: 1.55; background: #fff4ef; border: 1px solid #f0c7b9; border-radius: 9px; }
.inline-alert p { flex: 1; min-width: 150px; margin: 0; }
.text-action { min-height: 32px; padding: 0 4px; color: #7e231c; font: inherit; font-size: 13px; font-weight: 640; text-decoration: underline; text-underline-offset: 3px; background: transparent; border: 0; border-radius: 5px; cursor: pointer; }

.list-state { display: flex; flex-direction: column; align-items: center; min-width: 0; max-width: 100%; padding: 48px 24px 52px; text-align: center; background: var(--paper); border: 1px solid var(--line); border-radius: var(--radius-sheet); }
.state-icon { display: inline-grid; place-items: center; width: 60px; height: 60px; margin-bottom: 17px; color: var(--pine-700); background: var(--sage-soft); border: 1px solid #d1e0d6; border-radius: 17px; }
.state-icon-error { color: #8f382a; background: #fff0eb; border-color: #f0d2c7; }
.list-state h3 { max-width: 100%; margin: 0; color: var(--ink); font-size: 18px; font-weight: 660; letter-spacing: -0.02em; overflow-wrap: anywhere; }
.list-state p { max-width: 400px; margin: 8px 0 21px; color: var(--ink-2); font-size: 14px; line-height: 1.7; }

.skeleton-sheet, .bin-sheet { min-width: 0; max-width: 100%; overflow: hidden; background: var(--paper); border: 1px solid var(--line); border-radius: var(--radius-sheet); }
.skeleton-row { display: flex; align-items: center; gap: 16px; min-height: 89px; padding: 18px 22px; border-bottom: 1px solid var(--line-soft); }
.skeleton-row:last-child { border-bottom: 0; }
.skeleton { display: block; background: #e7ede6; border-radius: 6px; animation: skeleton-pulse 1.4s ease-in-out infinite; }
.skeleton-icon { flex: none; width: 40px; height: 40px; border-radius: 10px; }
.skeleton-main { display: grid; flex: 1; gap: 9px; }
.skeleton-title { width: min(40%, 220px); height: 15px; }
.skeleton-sub { width: min(60%, 340px); height: 10px; }
.skeleton-action { flex: none; width: 152px; height: 30px; }

.bin-list { margin: 0; padding: 0; list-style: none; }
.bin-row { display: flex; align-items: center; gap: 14px; min-width: 0; padding: 17px 19px 17px 21px; border-bottom: 1px solid var(--line-soft); }
.bin-row:last-child { border-bottom: 0; }
.bin-icon { display: inline-grid; place-items: center; flex: none; width: 40px; height: 40px; color: #8c493a; background: #fff4ee; border: 1px solid #efdbd2; border-radius: 10px; }
.bin-main { display: grid; grid-template-columns: minmax(0, 1fr); gap: 4px; flex: 1; min-width: 0; }
.bin-short { overflow: hidden; color: var(--pine-900); font-size: 14px; font-weight: 660; line-height: 1.45; text-overflow: ellipsis; white-space: nowrap; }
.bin-original { display: inline-flex; align-items: center; gap: 3px; min-width: 0; max-width: 100%; overflow: hidden; color: var(--ink-2); font-size: 12px; line-height: 1.55; }
.bin-original-text { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.bin-original :deep(svg) { flex: none; color: var(--muted); }
.bin-original:hover { color: var(--orange-text); text-decoration: underline; text-underline-offset: 3px; }
.bin-meta { display: flex; flex-wrap: wrap; gap: 4px 15px; margin-top: 2px; color: var(--muted); font-size: 11px; line-height: 1.5; }
.bin-meta span:first-child { color: #76584a; }
.bin-actions { display: flex; align-items: center; flex: none; gap: 8px; }
.restore-button { min-height: 36px; padding-inline: 13px; color: var(--pine-900); background: #edf4ee; border-color: #c5d9ca; }
.restore-button:hover:enabled { color: #f6f9ef; background: var(--pine-900); border-color: var(--pine-900); }
.purge-button { min-height: 36px; padding-inline: 10px; color: #8c3428; border: 1px solid transparent; border-radius: 9px; }
.purge-button:hover:not(:disabled) { color: var(--danger); background: #fff1eb; border-color: #f0cfc3; }

.toast { position: fixed; z-index: 90; left: 50%; bottom: 26px; display: inline-flex; align-items: center; gap: 9px; max-width: min(460px, calc(100vw - 32px)); padding: 11px 15px; color: #f5f8ef; font-size: 13px; font-weight: 560; line-height: 1.45; background: var(--pine-900); border: 1px solid rgb(255 255 255 / 0.11); border-radius: 10px; box-shadow: 0 15px 30px -12px rgb(12 33 28 / 0.45); transform: translateX(-50%); }
.toast :deep(svg) { flex: none; color: var(--lime); }
.toast-error { background: #74291f; }
.toast-error :deep(svg) { color: #ffd4c3; }
.toast-enter-active, .toast-leave-active { transition: opacity 160ms ease, transform 160ms ease; }
.toast-enter-from, .toast-leave-to { opacity: 0; transform: translate(-50%, 8px); }

.confirm-dialog { width: min(calc(100% - 32px), 448px); margin: auto; padding: 28px 27px 23px; color: var(--ink); background: var(--paper); border: 1px solid var(--line); border-radius: 16px; box-shadow: 0 26px 70px -20px rgb(9 28 23 / 0.45); }
.confirm-dialog::backdrop { background: rgb(7 24 20 / 0.54); backdrop-filter: blur(3px); }
.dialog-icon { display: inline-grid; place-items: center; width: 46px; height: 46px; margin-bottom: 17px; color: #8c3428; background: #fff0ea; border: 1px solid #f1d3c9; border-radius: 13px; }
.confirm-dialog h2 { margin: 0; color: var(--ink); font-size: 21px; font-weight: 680; letter-spacing: -0.025em; }
.confirm-dialog > p { margin: 10px 0 19px; color: var(--ink-2); font-size: 14px; line-height: 1.72; }
.delete-preview { display: grid; gap: 5px; padding: 11px 13px; background: #f6f8f3; border: 1px solid var(--line-soft); border-radius: 9px; }
.delete-preview-code { color: var(--ink); font-size: 13px; font-weight: 660; overflow-wrap: anywhere; }
.delete-preview-url { display: -webkit-box; overflow: hidden; color: var(--muted); font-size: 12px; line-height: 1.5; overflow-wrap: anywhere; -webkit-box-orient: vertical; -webkit-line-clamp: 2; }
.dialog-actions { display: flex; justify-content: flex-end; flex-wrap: wrap; gap: 9px; margin-top: 24px; }
.dialog-actions .secondary-button, .dialog-actions .danger-button { min-height: 41px; padding-inline: 16px; }

@media (max-width: 900px) {
  .search-box { min-height: 46px; }
  .search-box input { height: 44px; font-size: 16px; }
  .search-clear { width: 44px; height: 44px; margin-right: 1px; }
  .text-action { min-height: 44px; }
  .restore-button, .purge-button { min-height: 44px; }
  .empty-button { min-height: 44px; }
  .bin-original { align-items: center; min-height: 44px; }
  .dialog-actions .secondary-button, .dialog-actions .danger-button { min-height: 44px; }
}
@media (max-width: 760px) {
  .row-heading { align-items: center; gap: 10px 14px; }
  .page-heading p { display: none; }
  .recycle-page { gap: 14px; }
  .section-top { align-items: flex-start; gap: 10px; }
  .search-box { flex: 1 1 100%; width: auto; }
  .bin-row { flex-wrap: wrap; padding: 15px 14px 12px; gap: 10px; }
  .bin-main { flex-basis: calc(100% - 56px); }
  .bin-actions { width: 100%; justify-content: flex-end; padding-top: 9px; border-top: 1px solid var(--line-soft); }
  .restore-button { flex: 1; }
  .purge-button { min-width: 104px; border-color: #efd5cc; }
  .toast { bottom: calc(82px + env(safe-area-inset-bottom)); }
}
@media (max-width: 520px) {
  .page-heading h1 { font-size: 24px; }
  .recycle-note { padding: 10px 12px; }
  .recycle-note p { font-size: 12px; line-height: 1.5; }
  .list-state { padding: 34px 16px 38px; }
  .confirm-dialog { padding: 24px 21px 20px; }
  .dialog-actions { margin-top: 21px; }
}
@media (prefers-reduced-motion: reduce) {
  .skeleton, .spinner { animation: none; }
  .skeleton { opacity: 0.6; }
}
</style>
