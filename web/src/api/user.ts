import { ApiError, request } from '@/api/http'
import type { PasswordCredentials, UserProfile } from '@/types'

function normalizeProfile(value: unknown): UserProfile {
  if (!value || typeof value !== 'object') {
    throw new ApiError('用户资料响应格式不正确，请稍后重试。')
  }

  const profile = value as Record<string, unknown>
  return {
    nickname: typeof profile.nickname === 'string' ? profile.nickname : '',
    avatar: typeof profile.avatar === 'string' ? profile.avatar : '',
    gender: profile.gender === 0 || profile.gender === 1 ? profile.gender : null,
    signature: typeof profile.signature === 'string' ? profile.signature : ''
  }
}

export async function getCurrentUser(): Promise<UserProfile> {
  const response = await request<unknown>('/user', { method: 'GET' })
  return normalizeProfile(response)
}

export async function updateCurrentUser(profile: UserProfile): Promise<void> {
  await request<unknown>('/user', {
    method: 'PUT',
    body: profile
  })
}

export async function updatePassword(credentials: PasswordCredentials): Promise<void> {
  await request<unknown>('/user/password', {
    method: 'PUT',
    body: credentials
  })
}
