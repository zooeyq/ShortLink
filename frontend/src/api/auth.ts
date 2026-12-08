import axios from 'axios'
import type { ApiResult, LoginRequest, LoginUser } from '../types/auth'

const http = axios.create({
  baseURL: '/api',
  timeout: 10000,
  withCredentials: true,
})

/**
 * 类型守卫：判断值是否为非 null 的对象，并将类型收窄为 Record<string, unknown>。
 * 由于 JS 中 `typeof null === 'object'`，需额外排除 null。
 */
function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null
}

/**
 * 解析并校验后端响应对象，将原始 JSON（字段 msg）转换为前端统一的 ApiResult 类型（字段 message）。
 * 校验失败时抛出异常，防止后续业务代码在格式错误的数据上静默运行。
 *
 * @param value - axios 返回的原始响应体，类型为 unknown 以强制运行时校验
 * @returns 结构合法的 ApiResult 对象，字段名已对齐前端类型定义
 * @throws 当响应不是对象、缺少 code/msg/data 字段或类型不匹配时抛出 Error
 */
function parseResult(value: unknown): ApiResult<unknown> {
  if (
    !isRecord(value) ||
    typeof value.code !== 'number' ||
    typeof value.msg !== 'string' ||
    !('data' in value)
  ) {
    throw new Error('后端响应格式不正确，应为 { code, msg, data }')
  }
  return { code: value.code, message: value.msg, data: value.data }
}

/**
 * 「解包」后端响应：先调用 parseResult 完成格式校验，再判断业务状态码是否成功（code == 1）。
 * 业务失败时抛出携带后端 message 的异常，成功时仅返回 data 字段，供调用方直接使用业务数据。
 *
 * @param value - axios 返回的原始响应体
 * @returns 后端响应中的 data 字段，即业务数据本体
 * @throws 当响应格式非法（由 parseResult 抛出）或业务状态码非 1 时抛出 Error
 */
function unwrap(value: unknown): unknown {
  const result = parseResult(value)
  if (result.code != 1) {
    throw new Error(result.message || '操作失败')
  }
  return result.data
}

/**
 * 校验并构造 LoginUser 对象，确保后端返回的用户数据满足前端类型约束。
 * 其中 id、username 为必填字符串，nickname 允许为 null（用户未设置昵称）或字符串。
 *
 * @param value - 后端返回的原始用户数据，通常是 unwrap 后的 data 字段
 * @returns 结构合法的 LoginUser 对象
 * @throws 当 value 不是对象、缺少必填字段或字段类型不匹配时抛出 Error
 */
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

/**
 * 从 catch 块捕获的 unknown 错误中提取用户友好的提示信息，优先采用后端返回的业务错误消息。
 * 处理优先级：axios 响应体的 msg 字段 → 超时 → 无响应 → HTTP 状态码；非 axios 错误则兜底为 Error.message 或通用文案。
 *
 * @param error - catch 块捕获的原始错误对象，类型为 unknown 以覆盖所有可能的错误来源
 * @returns 适合直接展示给用户的错误提示字符串
 */
export function getErrorMessage(error: unknown): string {
  if (axios.isAxiosError(error)) {
    const body = error.response?.data
    if (isRecord(body) && typeof body.msg === 'string') {
      return body.msg
    }
    if (error.code === 'ECONNABORTED') return '请求超时，请检查网络连接'
    if (!error.response) return '无法连接后端，请检查服务和代理'
    return `请求失败，HTTP 状态码 ${error.response.status}`
  }
  return error instanceof Error ? error.message : '发生未知错误'
}

/**
 * 调用后端登录接口，提交账号密码并返回当前登录用户的信息。
 * 内部自动完成响应格式校验、业务状态码判断和用户数据构造，成功时直接返回可用的 LoginUser 对象。
 *
 * @param payload - 登录请求体，包含 username 和 password
 * @returns Promise 解析为已校验的 LoginUser 对象
 * @throws 当网络异常、后端业务失败、响应格式错误或用户数据不合法时抛出 Error
 */
export async function login(payload: LoginRequest): Promise<LoginUser> {
  const response = await http.post('/auth/login', payload)
  return parseUser(unwrap(response.data))
}

/**
 * 获取当前登录用户信息，用于页面初始化时判断登录态。
 * 与 login 的错误处理策略不同：401 未登录被视为正常业务状态，返回 null 而不抛异常；
 * 网络异常、后端业务失败、响应格式错误等其他异常仍向上抛出，由调用方决定如何处理。
 *
 * @returns Promise 解析为已校验的 LoginUser 对象；未登录时返回 null
 * @throws 仅当非 401 的异常发生时抛出（如网络断开、后端 500、数据格式不合法等）
 */
export async function getCurrentUser(): Promise<LoginUser | null> {
  try {
    const response = await http.get('/auth/me')
    return parseUser(unwrap(response.data))
  } catch (error: unknown) {
    if (axios.isAxiosError(error) && error.response?.status === 401) {
      return null
    }
    throw error
  }
}

/**
 * 调用后端登出接口，清除服务端登录态（如会话 Cookie）。
 * 内部通过 unwrap 完成响应格式校验和业务状态码判断，失败时抛出异常供调用方处理。
 *
 * @returns Promise 解析为 void，登出成功无额外数据返回
 * @throws 当网络异常、后端业务失败或响应格式错误时抛出 Error
 */
export async function logout(): Promise<void> {
  const response = await http.post('/auth/logout')
  unwrap(response.data)
}
