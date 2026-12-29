import type { ShortLink } from '../types/link'

export const MAX_REMARK_LENGTH = 100

export function remarkLength(value: string): number {
  return Array.from(value.trim()).length
}

export function matchesLinkSearch(link: ShortLink, keyword: string): boolean {
  return [link.shortCode, link.shortUrl, link.originalUrl, link.remark]
    .some(value => value?.toLowerCase().includes(keyword))
}
