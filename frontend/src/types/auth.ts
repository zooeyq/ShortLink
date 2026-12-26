export interface LoginRequest {
  username: string
  password: string
}

export interface LoginUser {
  id: string
  username: string
  nickname: string | null
}
