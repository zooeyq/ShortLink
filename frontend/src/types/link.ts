/** 服务器本地时间，格式为 yyyy-MM-dd HH:mm:ss。 */
export type LocalDateTime = string

/** POST /api/links，创建人由登录会话确定。 */
export interface CreateLinkRequest {
  originalUrl: string
  remark?: string | null
  /** 省略或传 null 表示永久有效。 */
  expiresAt?: LocalDateTime | null
  /** 省略或传 null 表示由服务端自动生成。 */
  customCode?: string | null
  /** 可选分组；省略或传 null 表示未分组。 */
  groupId?: number | null
}

/** 创建成功后返回的 data。 */
export interface CreateLinkResponse {
  id: number
  originalUrl: string
  remark: string | null
  shortCode: string
  /** 可直接复制或访问的完整短链接。 */
  shortUrl: string
  expiresAt: LocalDateTime | null
  groupId: number | null
}

/** GET /api/links 的每条记录，也是启停成功后返回的完整记录。 */
export interface ShortLink extends CreateLinkResponse {
  userId: number
  /** 启用的链接仍可能已过期，展示状态时还需检查 expiresAt。 */
  enabled: boolean
  createdAt: LocalDateTime
  updatedAt: LocalDateTime
  clickCount: number
  lastAccessedAt: LocalDateTime | null
  groupName: string | null
  /** 非 null 表示在回收站中，不参与普通短链列表与访问分析。 */
  deletedAt: LocalDateTime | null
}

/** PATCH /api/links/{id}，链接 ID 放在路径中。 */
export interface UpdateLinkRequest {
  enabled: boolean
}

export type LinkStatus = 'active' | 'inactive' | 'expired'

export interface LinkGroup {
  id: number
  userId: number
  name: string
  sortOrder: number
  linkCount: number
  createdAt: LocalDateTime
  updatedAt: LocalDateTime
}

export interface BatchCreateResponse {
  createdCount: number
  links: CreateLinkResponse[]
}
