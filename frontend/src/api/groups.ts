import type { LinkGroup } from '../types/link'
import { isRecord, request } from './request'

function parseGroup(value: unknown): LinkGroup {
  if (
    !isRecord(value) || typeof value.id !== 'number' || !Number.isSafeInteger(value.id) ||
    typeof value.userId !== 'number' || typeof value.name !== 'string' ||
    typeof value.sortOrder !== 'number' || typeof value.linkCount !== 'number' ||
    typeof value.createdAt !== 'string' || typeof value.updatedAt !== 'string'
  ) {
    throw new Error('分组数据格式不正确')
  }
  const { id, userId, name, sortOrder, linkCount, createdAt, updatedAt } = value
  return { id, userId, name, sortOrder, linkCount, createdAt, updatedAt }
}

function parseGroups(value: unknown): LinkGroup[] {
  if (!Array.isArray(value)) throw new Error('分组列表格式不正确')
  return value.map(parseGroup)
}

export async function getGroups(signal?: AbortSignal): Promise<LinkGroup[]> {
  return parseGroups(await request.get('/groups', signal))
}

export async function createGroup(name: string, signal?: AbortSignal): Promise<LinkGroup> {
  return parseGroup(await request.post('/groups', { name }, signal))
}

export async function renameGroup(id: number, name: string, signal?: AbortSignal): Promise<LinkGroup> {
  return parseGroup(await request.patch(`/groups/${id}`, { name }, signal))
}

export async function deleteGroup(id: number, signal?: AbortSignal): Promise<void> {
  await request.delete(`/groups/${id}`, signal)
}

export async function reorderGroups(groupIds: number[], signal?: AbortSignal): Promise<LinkGroup[]> {
  return parseGroups(await request.put('/groups/order', { groupIds }, signal))
}
