export interface ApiResult<T> {
    code: number
    message: string
    data: T | null
}

export interface LoginRequest {
    username: string
    password: string
}

export interface LoginUser {
    id: string
    username: string
    nickname: string | null
}
