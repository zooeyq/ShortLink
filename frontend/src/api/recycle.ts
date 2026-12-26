import type { ShortLink } from '../types/link'
import { request } from './request'
import { parseShortLink } from './links'

export async function getRecycleBin(signal?: AbortSignal): Promise<ShortLink[]> {
  const data = await request.get('/recycle-bin', signal)
  if (!Array.isArray(data)) throw new Error('回收站列表格式不正确')
  return data.map(parseShortLink)
}

export async function restoreLink(id: number, signal?: AbortSignal): Promise<ShortLink> {
  return parseShortLink(await request.post(`/recycle-bin/${id}/restore`, undefined, signal))
}

export async function purgeLink(id: number, signal?: AbortSignal): Promise<void> {
  await request.delete(`/recycle-bin/${id}`, signal)
}

export async function purgeAllRecycleBin(signal?: AbortSignal): Promise<number> {
  const data = await request.delete('/recycle-bin', signal)
  if (typeof data !== 'number' || !Number.isSafeInteger(data) || data < 0) {
    throw new Error('清空回收站的结果格式不正确')
  }
  return data
}
