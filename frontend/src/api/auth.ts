import type { LoginRequest, LoginUser } from '../types/auth'
import { isRecord, isUnauthorized, request } from './request'

function parseUser(value: unknown): LoginUser {
  if (
    !isRecord(value) ||
    typeof value.id !== 'string' ||
    typeof value.username !== 'string' ||
    (value.nickname !== null && typeof value.nickname !== 'string')
  ) {
    throw new Error('用户数据格式不正确')
  }
  return { id: value.id, username: value.username, nickname: value.nickname }
}

export async function login(payload: LoginRequest): Promise<LoginUser> {
  return parseUser(await request.post('/auth/login', payload))
}

export async function getCurrentUser(): Promise<LoginUser | null> {
  try {
    return parseUser(await request.get('/auth/me'))
  } catch (error) {
    // 打开页面时没有会话是正常状态，保留其他错误供登录页展示。
    if (isUnauthorized(error)) return null
    throw error
  }
}

export async function logout(): Promise<void> {
  await request.post('/auth/logout')
}
