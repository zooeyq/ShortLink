import type {
  BatchCreateResponse, CreateLinkRequest, CreateLinkResponse, ShortLink, UpdateLinkRequest,
} from '../types/link'
import { isRecord, request } from './request'

export function isWebUrl(value: unknown): value is string {
  if (typeof value !== 'string' || !/^https?:\/\//i.test(value)) return false
  try {
    return Boolean(new URL(value).hostname)
  } catch {
    return false
  }
}

function parseCreated(value: unknown): CreateLinkResponse {
  if (
    !isRecord(value) || typeof value.id !== 'number' || !Number.isSafeInteger(value.id) ||
    typeof value.shortCode !== 'string' || !isWebUrl(value.shortUrl) ||
    !isWebUrl(value.originalUrl) ||
    (value.expiresAt !== null && typeof value.expiresAt !== 'string') ||
    !(value.groupId === null || (typeof value.groupId === 'number' && Number.isSafeInteger(value.groupId)))
  ) {
    throw new Error('短链接数据格式不正确')
  }
  const { id, shortCode, shortUrl, originalUrl, expiresAt, groupId } = value
  const remark = typeof value.remark === 'string' ? value.remark : null
  return { id, shortCode, shortUrl, originalUrl, expiresAt, groupId, remark }
}

export function parseShortLink(value: unknown): ShortLink {
  const created = parseCreated(value)
  if (
    !isRecord(value) || typeof value.userId !== 'number' ||
    typeof value.enabled !== 'boolean' || typeof value.createdAt !== 'string' ||
    typeof value.updatedAt !== 'string' ||
    typeof value.clickCount !== 'number' || !Number.isSafeInteger(value.clickCount) || value.clickCount < 0 ||
    (value.lastAccessedAt !== null && typeof value.lastAccessedAt !== 'string') ||
    !(value.groupName === null || typeof value.groupName === 'string') ||
    !(value.deletedAt === null || typeof value.deletedAt === 'string')
  ) {
    throw new Error('短链接记录格式不正确')
  }
  const { userId, enabled, createdAt, updatedAt, clickCount, lastAccessedAt, groupName, deletedAt } = value
  return { ...created, userId, enabled, createdAt, updatedAt, clickCount, lastAccessedAt, groupName, deletedAt }
}

export async function getLinks(signal?: AbortSignal): Promise<ShortLink[]> {
  const data = await request.get('/links', signal)
  if (!Array.isArray(data)) throw new Error('短链接列表格式不正确')
  return data.map(parseShortLink)
}

export async function createLink(
  { originalUrl, remark, expiresAt = null, customCode = null, groupId = null }: CreateLinkRequest,
  signal?: AbortSignal,
): Promise<CreateLinkResponse> {
  return parseCreated(await request.post('/links', { originalUrl, remark, expiresAt, customCode, groupId }, signal))
}

export async function updateLinkRemark(
  id: number, remark: string | null, signal?: AbortSignal,
): Promise<ShortLink> {
  return parseShortLink(await request.patch(`/links/${id}/remark`, { remark }, signal))
}

export async function createLinks(links: CreateLinkRequest[], signal?: AbortSignal): Promise<BatchCreateResponse> {
  const data = await request.post('/links/batch', { links }, signal)
  if (
    !isRecord(data) || typeof data.createdCount !== 'number' || !Number.isSafeInteger(data.createdCount) ||
    data.createdCount < 0 || !Array.isArray(data.links) || data.links.length !== data.createdCount
  ) {
    throw new Error('批量创建结果格式不正确')
  }
  return { createdCount: data.createdCount, links: data.links.map(parseCreated) }
}

export async function moveLinkToGroup(
  id: number, groupId: number | null, signal?: AbortSignal,
): Promise<ShortLink> {
  return parseShortLink(await request.patch(`/links/${id}/group`, { groupId }, signal))
}

export async function updateLinkStatus(
  id: number,
  { enabled }: UpdateLinkRequest,
  signal?: AbortSignal,
): Promise<ShortLink> {
  return parseShortLink(await request.patch(`/links/${id}`, { enabled }, signal))
}

export async function deleteLink(id: number, signal?: AbortSignal): Promise<void> {
  await request.delete(`/links/${id}`, signal)
}
