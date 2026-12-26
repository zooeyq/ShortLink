import { onMounted, onUnmounted, reactive, ref } from 'vue'
import { createGroup, deleteGroup, getGroups, renameGroup, reorderGroups } from '../api/groups'
import { getErrorMessage, isUnauthorized } from '../api/request'
import type { LinkGroup } from '../types/link'

export type GroupNoticeTone = 'success' | 'error'

export function useGroups(onExpired: () => void) {
  const groups = ref<LinkGroup[]>([])
  const loading = ref(true)
  const listError = ref('')
  const reordering = ref(false)
  const busyIds = reactive(new Set<number>())
  const notice = ref('')
  const noticeTone = ref<GroupNoticeTone>('success')
  const session = new AbortController()
  let loadId = 0
  let noticeTimer = 0

  function notify(message: string, tone: GroupNoticeTone = 'success') {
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

  async function reload() {
    const id = ++loadId
    loading.value = true
    listError.value = ''
    try {
      const rows = await getGroups(session.signal)
      if (id !== loadId || session.signal.aborted) return
      groups.value = rows
    } catch (error) {
      if (id === loadId) handleError(error, message => { listError.value = message })
    } finally {
      if (id === loadId) loading.value = false
    }
  }

  async function add(name: string): Promise<boolean> {
    try {
      const group = await createGroup(name.trim(), session.signal)
      if (session.signal.aborted) return false
      groups.value = [...groups.value, group].sort((a, b) => a.sortOrder - b.sortOrder)
      notify('分组已创建')
      return true
    } catch (error) {
      handleError(error, message => notify(message, 'error'))
      return false
    }
  }

  async function rename(id: number, name: string): Promise<boolean> {
    if (busyIds.has(id)) return false
    busyIds.add(id)
    try {
      const updated = await renameGroup(id, name.trim(), session.signal)
      if (session.signal.aborted) return false
      const index = groups.value.findIndex(group => group.id === id)
      if (index !== -1) groups.value[index] = updated
      notify('分组名称已更新')
      return true
    } catch (error) {
      handleError(error, message => notify(message, 'error'))
      return false
    } finally {
      busyIds.delete(id)
    }
  }

  async function remove(id: number): Promise<boolean> {
    if (busyIds.has(id)) return false
    busyIds.add(id)
    try {
      await deleteGroup(id, session.signal)
      if (session.signal.aborted) return false
      groups.value = groups.value.filter(group => group.id !== id)
      notify('分组已删除，组内短链接保留在未分组')
      return true
    } catch (error) {
      handleError(error, message => notify(message, 'error'))
      return false
    } finally {
      busyIds.delete(id)
    }
  }

  async function move(id: number, direction: -1 | 1): Promise<void> {
    if (reordering.value || busyIds.has(id)) return
    const index = groups.value.findIndex(group => group.id === id)
    const target = index + direction
    if (index < 0 || target < 0 || target >= groups.value.length) return
    const next = [...groups.value]
    ;[next[index], next[target]] = [next[target], next[index]]
    reordering.value = true
    try {
      const rows = await reorderGroups(next.map(group => group.id), session.signal)
      if (session.signal.aborted) return
      groups.value = rows
      notify('分组顺序已更新')
    } catch (error) {
      handleError(error, message => notify(message, 'error'))
    } finally {
      reordering.value = false
    }
  }

  onMounted(() => { void reload() })

  onUnmounted(() => {
    session.abort()
    window.clearTimeout(noticeTimer)
  })

  return {
    groups, loading, listError, reordering, busyIds, notice, noticeTone,
    reload, add, rename, remove, move, notify,
  }
}
