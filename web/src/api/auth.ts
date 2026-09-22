import { ApiError, request } from '@/api/http'
import type { AuthTokens, RefreshTokens } from '@/types'

export interface LoginCredentials {
  username: string
  password: string
}

export interface RegisterCredentials extends LoginCredentials {
  nickname?: string
  avatar?: string
  gender?: number
  signature?: string
}

export type LoginResponse = AuthTokens
export type RegisterResponse = AuthTokens
export type RefreshResponse = RefreshTokens

function isLoginResponse(value: unknown): value is LoginResponse {
  if (!value || typeof value !== 'object') return false

  const response = value as Record<string, unknown>
  return typeof response.userId === 'number'
    && Number.isFinite(response.userId)
    && typeof response.username === 'string'
    && typeof response.accessToken === 'string'
    && response.accessToken.length > 0
    && typeof response.refreshToken === 'string'
    && response.refreshToken.length > 0
}

function isRefreshResponse(value: unknown): value is RefreshResponse {
  if (!value || typeof value !== 'object') return false

  const response = value as Record<string, unknown>
  return typeof response.accessToken === 'string'
    && response.accessToken.length > 0
    && typeof response.refreshToken === 'string'
    && response.refreshToken.length > 0
}

export async function login(credentials: LoginCredentials): Promise<LoginResponse> {
  const response = await request<unknown>('/login', {
    method: 'POST',
    auth: false,
    body: credentials
  })

  if (!isLoginResponse(response)) {
    throw new ApiError('登录响应格式不正确，请稍后重试。')
  }

  return response
}

export async function register(credentials: RegisterCredentials): Promise<RegisterResponse> {
  const response = await request<unknown>('/register', {
    method: 'POST',
    auth: false,
    body: credentials
  })

  if (!isLoginResponse(response)) {
    throw new ApiError('注册响应格式不正确，请稍后重试。')
  }

  return response
}

export async function refreshAccessToken(refreshToken: string): Promise<RefreshResponse> {
  const response = await request<unknown>('/refresh', {
    method: 'POST',
    auth: false,
    body: { refreshToken }
  })

  if (!isRefreshResponse(response)) {
    throw new ApiError('刷新令牌响应格式不正确，请重新登录。')
  }

  return response
}

export async function logout(): Promise<void> {
  await request<unknown>('/logout', {
    method: 'POST',
    auth: true
  })
}
