import axios from 'axios'

const http = axios.create({
  baseURL: '/api',
  timeout: 10000,
  withCredentials: true,
})

export function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

// 这里只校验通用 Result，具体 data 的结构由对应的业务模块检查。
function unwrap(value: unknown): unknown {
  if (!isRecord(value) || typeof value.code !== 'number' ||
      typeof value.msg !== 'string' || !('data' in value)) {
    throw new Error('后端响应格式不正确，应为 { code, msg, data }')
  }
  if (value.code !== 1) throw new Error(value.msg || '操作失败')
  return value.data
}

export const request = {
  async get(url: string, signal?: AbortSignal) {
    return unwrap((await http.get<unknown>(url, { signal })).data)
  },
  async post(url: string, data?: unknown, signal?: AbortSignal) {
    return unwrap((await http.post<unknown>(url, data, { signal })).data)
  },
  async patch(url: string, data: unknown, signal?: AbortSignal) {
    return unwrap((await http.patch<unknown>(url, data, { signal })).data)
  },
  async put(url: string, data: unknown, signal?: AbortSignal) {
    return unwrap((await http.put<unknown>(url, data, { signal })).data)
  },
  async delete(url: string, signal?: AbortSignal) {
    return unwrap((await http.delete<unknown>(url, { signal })).data)
  },
}

export function isUnauthorized(error: unknown): boolean {
  return axios.isAxiosError(error) && error.response?.status === 401
}

export function getErrorMessage(error: unknown): string {
  if (axios.isAxiosError(error)) {
    const body: unknown = error.response?.data
    if (isRecord(body) && typeof body.msg === 'string' && body.msg) return body.msg
    if (error.code === 'ECONNABORTED') return '请求超时，请检查网络连接'
    if (!error.response) return '无法连接后端，请检查服务和代理'
    return `请求失败，HTTP 状态码 ${error.response.status}`
  }
  return error instanceof Error ? error.message : '发生未知错误'
}
