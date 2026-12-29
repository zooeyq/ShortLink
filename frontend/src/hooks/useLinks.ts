import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import { getGroups } from '../api/groups'
import {
  createLink, createLinks, deleteLink, getLinks, isWebUrl, moveLinkToGroup, updateLinkRemark, updateLinkStatus,
} from '../api/links'
import { getErrorMessage, isUnauthorized } from '../api/request'
import type {
  BatchCreateResponse, CreateLinkRequest, CreateLinkResponse, LinkGroup, LinkStatus, ShortLink,
} from '../types/link'
import { getLinkStatus, statusLabels, toLocalApiDateTime } from '../utils/link-format'
import { matchesLinkSearch, MAX_REMARK_LENGTH, remarkLength } from '../utils/link-remark'

export type StatusFilter = LinkStatus | 'all'
export type NoticeTone = 'success' | 'error'

const CUSTOM_CODE_PATTERN = /^[A-Za-z0-9_-]{3,16}$/

export function useLinks(onExpired: () => void, initialGroupId: number | null = null) {
  const links = ref<ShortLink[]>([])
  const groups = ref<LinkGroup[]>([])
  const originalUrl = ref('')
  const remark = ref('')
  const customCode = ref('')
  const expiresAt = ref('')
  const createGroupId = ref<number | null>(initialGroupId)
  const groupFilterId = ref<number | null>(initialGroupId)
  const createdLink = ref<CreateLinkResponse | null>(null)
  const batchResult = ref<BatchCreateResponse | null>(null)
  const loading = ref(true)
  const creating = ref(false)
  const creatingBatch = ref(false)
  const batchError = ref('')
  const updating = reactive(new Set<number>())
  const moving = reactive(new Set<number>())
  const deleting = reactive(new Set<number>())
  const remarkSaving = ref(false)
  const remarkError = ref('')
  const listError = ref('')
  const formError = ref('')
  const notice = ref('')
  const noticeTone = ref<NoticeTone>('success')
  const query = ref('')
  const statusFilter = ref<StatusFilter>('all')
  const now = ref(Date.now())
  const session = new AbortController()
  let clock: number
  let noticeTimer: number
  let loadId = 0
  // 刷新期间可能有启停/删除请求先返回，避免较早的列表快照覆盖最新状态。
  const changedDuringLoad = new Map<number, ShortLink>()
  const deletedDuringLoad = new Set<number>()

  const activeGroup = computed(() => groups.value.find(group => group.id === groupFilterId.value) ?? null)
  const groupScopedLinks = computed(() => {
    if (groupFilterId.value === null) return links.value
    return links.value.filter(link => link.groupId === groupFilterId.value)
  })

  const statusCounts = computed<Record<LinkStatus, number>>(() => {
    const counts: Record<LinkStatus, number> = { active: 0, inactive: 0, expired: 0 }
    for (const link of groupScopedLinks.value) counts[getLinkStatus(link, now.value)] += 1
    return counts
  })

  const visibleLinks = computed(() => {
    const keyword = query.value.trim().toLowerCase()
    return groupScopedLinks.value.filter((link) => {
      if (statusFilter.value !== 'all' && getLinkStatus(link, now.value) !== statusFilter.value) return false
      if (!keyword) return true
      return matchesLinkSearch(link, keyword)
    })
  })

  const hasActiveFilters = computed(() => query.value.trim() !== '' || statusFilter.value !== 'all' || groupFilterId.value !== null)

  function groupName(groupId: number | null) {
    if (groupId === null) return '未分组'
    return groups.value.find(group => group.id === groupId)?.name ?? `分组 #${groupId}`
  }

  function statusOf(link: ShortLink) {
    return statusLabels[getLinkStatus(link, now.value)]
  }

  function notify(message: string, tone: NoticeTone = 'success') {
    if (session.signal.aborted) return
    window.clearTimeout(noticeTimer)
    noticeTone.value = tone
    notice.value = message
    noticeTimer = window.setTimeout(() => { notice.value = '' }, tone === 'error' ? 5000 : 3000)
  }

  function handleError(error: unknown, show: (message: string) => void) {
    if (session.signal.aborted) return
    if (isUnauthorized(error)) {
      session.abort()
      onExpired()
    } else {
      show(getErrorMessage(error))
    }
  }

  async function loadGroups() {
    try {
      const rows = await getGroups(session.signal)
      if (session.signal.aborted) return
      groups.value = rows
      if (groupFilterId.value !== null && !rows.some(group => group.id === groupFilterId.value)) {
        groupFilterId.value = null
      }
      if (createGroupId.value !== null && !rows.some(group => group.id === createGroupId.value)) {
        createGroupId.value = null
      }
    } catch (error) {
      handleError(error, () => {})
    }
  }

  async function reload() {
    const id = ++loadId
    changedDuringLoad.clear()
    deletedDuringLoad.clear()
    loading.value = true
    listError.value = ''
    try {
      const rows = await getLinks(session.signal)
      if (id !== loadId || session.signal.aborted) return
      links.value = rows
        .filter(row => !deletedDuringLoad.has(row.id))
        .map(row => changedDuringLoad.get(row.id) ?? row)
    } catch (error) {
      if (id === loadId) handleError(error, message => { listError.value = message })
    } finally {
      if (id === loadId) loading.value = false
    }
  }

  function clearFeedback() {
    formError.value = ''
    createdLink.value = null
    batchError.value = ''
  }

  function clearBatchResult() {
    batchResult.value = null
  }

  function resetFilters() {
    query.value = ''
    statusFilter.value = 'all'
    groupFilterId.value = null
  }

  async function create() {
    if (creating.value) return
    formError.value = ''
    createdLink.value = null
    batchResult.value = null
    const url = originalUrl.value.trim()
    const code = customCode.value.trim()
    if (!isWebUrl(url)) {
      formError.value = '请输入以 http:// 或 https:// 开头的有效网址'
      return
    }
    if (code && !CUSTOM_CODE_PATTERN.test(code)) {
      formError.value = '自定义后缀需为 3–16 位字母、数字、下划线或连字符'
      return
    }
    if (expiresAt.value && !(Date.parse(expiresAt.value) > Date.now())) {
      formError.value = '到期时间必须晚于当前时间'
      return
    }
    const normalizedRemark = remark.value.trim()
    if (remarkLength(normalizedRemark) > MAX_REMARK_LENGTH) {
      formError.value = '备注最多 100 个字符'
      return
    }
    creating.value = true
    try {
      const created = await createLink({
        originalUrl: url,
        remark: normalizedRemark || undefined,
        expiresAt: expiresAt.value ? toLocalApiDateTime(expiresAt.value) : null,
        customCode: code || null,
        groupId: createGroupId.value,
      }, session.signal)
      if (session.signal.aborted) return
      createdLink.value = created
      originalUrl.value = ''
      remark.value = ''
      customCode.value = ''
      expiresAt.value = ''
      query.value = ''
      statusFilter.value = 'all'
      groupFilterId.value = created.groupId
      await reload()
      void loadGroups()
    } catch (error) {
      handleError(error, message => { formError.value = message })
    } finally {
      creating.value = false
    }
  }

  async function createBatch(items: CreateLinkRequest[]): Promise<boolean> {
    if (creatingBatch.value) return false
    batchError.value = ''
    createdLink.value = null
    creatingBatch.value = true
    try {
      const result = await createLinks(items, session.signal)
      if (session.signal.aborted) return false
      batchResult.value = result
      query.value = ''
      statusFilter.value = 'all'
      await reload()
      void loadGroups()
      return true
    } catch (error) {
      handleError(error, message => { batchError.value = message })
      return false
    } finally {
      creatingBatch.value = false
    }
  }

  async function saveRemark(link: ShortLink, draft: string): Promise<boolean> {
    if (remarkSaving.value || updating.has(link.id) || moving.has(link.id) || deleting.has(link.id)) return false
    remarkError.value = ''
    if (remarkLength(draft) > MAX_REMARK_LENGTH) {
      remarkError.value = '备注最多 100 个字符'
      return false
    }
    remarkSaving.value = true
    try {
      const updated = await updateLinkRemark(link.id, draft.trim() || null, session.signal)
      if (session.signal.aborted) return false
      const index = links.value.findIndex(row => row.id === link.id)
      if (index !== -1) links.value[index] = updated
      if (loading.value) changedDuringLoad.set(link.id, updated)
      notify(updated.remark ? '备注已保存' : '备注已清空')
      return true
    } catch (error) {
      handleError(error, message => { remarkError.value = message })
      return false
    } finally {
      remarkSaving.value = false
    }
  }

  async function toggle(link: ShortLink) {
    if (updating.has(link.id)) return
    updating.add(link.id)
    try {
      const updated = await updateLinkStatus(link.id, { enabled: !link.enabled }, session.signal)
      if (session.signal.aborted) return
      const index = links.value.findIndex(row => row.id === link.id)
      if (index !== -1) links.value[index] = updated
      if (loading.value) changedDuringLoad.set(link.id, updated)
      const status = getLinkStatus(updated, Date.now())
      if (status === 'expired') notify('已重新启用，但链接已超过到期时间', 'error')
      else if (status === 'active') notify('短链接已启用')
      else notify('短链接已停用')
    } catch (error) {
      handleError(error, message => notify(message, 'error'))
    } finally {
      updating.delete(link.id)
    }
  }

  async function move(link: ShortLink, groupId: number | null): Promise<boolean> {
    if (moving.has(link.id) || link.groupId === groupId) return false
    moving.add(link.id)
    try {
      const updated = await moveLinkToGroup(link.id, groupId, session.signal)
      if (session.signal.aborted) return false
      const index = links.value.findIndex(row => row.id === link.id)
      if (index !== -1) links.value[index] = updated
      notify(`已移动到「${groupName(groupId)}」`)
      void loadGroups()
      return true
    } catch (error) {
      handleError(error, message => notify(message, 'error'))
      return false
    } finally {
      moving.delete(link.id)
    }
  }

  async function remove(link: ShortLink): Promise<boolean> {
    if (deleting.has(link.id)) return false
    deleting.add(link.id)
    try {
      await deleteLink(link.id, session.signal)
      if (session.signal.aborted) return false
      if (loading.value) deletedDuringLoad.add(link.id)
      links.value = links.value.filter(row => row.id !== link.id)
      if (createdLink.value?.id === link.id) createdLink.value = null
      if (batchResult.value?.links.some(row => row.id === link.id)) {
        batchResult.value = {
          ...batchResult.value,
          links: batchResult.value.links.filter(row => row.id !== link.id),
          createdCount: batchResult.value.links.filter(row => row.id !== link.id).length,
        }
      }
      notify('短链接已移入回收站，可随时恢复')
      void loadGroups()
      return true
    } catch (error) {
      handleError(error, message => notify(message, 'error'))
      return false
    } finally {
      deleting.delete(link.id)
    }
  }

  onMounted(() => {
    void reload()
    void loadGroups()
    clock = window.setInterval(() => { now.value = Date.now() }, 30_000)
  })

  onUnmounted(() => {
    session.abort()
    window.clearInterval(clock)
    window.clearTimeout(noticeTimer)
  })

  return {
    links, groups, visibleLinks, groupScopedLinks, groupFilterId, createGroupId, activeGroup,
    query, originalUrl, remark, customCode, expiresAt, createdLink, batchResult, remarkSaving, remarkError, saveRemark,
    loading, creating, creatingBatch, batchError, updating, moving, deleting, listError, formError, notice, noticeTone,
    statusFilter, statusCounts, hasActiveFilters, now,
    reload, loadGroups, create, createBatch, toggle, move, remove, statusOf, notify, groupName, clearFeedback,
    clearBatchResult, resetFilters,
  }
}
