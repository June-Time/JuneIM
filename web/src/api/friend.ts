import { ApiError, request } from '@/api/http'
import type { PageResult, PublicUser } from '@/types'

export interface FriendRelation {
  id: number
  userId: number
  friendId: number
}

export interface FriendApplication {
  id: number
  applicantId: number
  receiverId: number
  applyMessage?: string
  status: number
  isRead: number
  createTime?: string
  applicant?: PublicUser
}

function asNumber(value: unknown): number | null {
  return typeof value === 'number' && Number.isFinite(value) ? value : null
}

function normalizeFriendStatus(value: unknown): boolean | null {
  if (typeof value === 'boolean') return value

  if (typeof value === 'number') {
    if (value === 1) return true
    if (value === 0) return false
    return null
  }

  if (typeof value === 'string') {
    const normalized = value.trim().toLowerCase()
    if (normalized === 'true' || normalized === '1') return true
    if (normalized === 'false' || normalized === '0') return false
    return null
  }

  if (value && typeof value === 'object') {
    const data = value as Record<string, unknown>
    if ('data' in data) return normalizeFriendStatus(data.data)
    if ('isFriend' in data) return normalizeFriendStatus(data.isFriend)
    if ('flag' in data) return normalizeFriendStatus(data.flag)
  }

  return null
}

function normalizePage<T>(value: unknown, normalizeItem: (item: unknown) => T): PageResult<T> {
  if (!value || typeof value !== 'object') throw new ApiError('分页响应格式不正确，请稍后重试。')
  const data = value as Record<string, unknown>
  const total = asNumber(data.total)
  const pageList = Array.isArray(data.pageList) ? data.pageList : null
  if (total === null || pageList === null) throw new ApiError('分页响应格式不正确，请稍后重试。')
  return { total, pageList: pageList.map(normalizeItem) }
}

function normalizeRelation(value: unknown): FriendRelation {
  if (!value || typeof value !== 'object') throw new ApiError('好友列表响应格式不正确，请稍后重试。')
  const item = value as Record<string, unknown>
  const id = asNumber(item.id)
  const userId = asNumber(item.userId)
  const friendId = asNumber(item.friendId)
  if (id === null || userId === null || friendId === null) throw new ApiError('好友列表响应格式不正确，请稍后重试。')
  return { id, userId, friendId }
}

function normalizeApplication(value: unknown): FriendApplication {
  if (!value || typeof value !== 'object') throw new ApiError('好友申请响应格式不正确，请稍后重试。')
  const item = value as Record<string, unknown>
  const id = asNumber(item.id)
  const applicantId = asNumber(item.applicantId)
  const receiverId = asNumber(item.receiverId)
  const status = asNumber(item.status)
  const isRead = asNumber(item.isRead)
  if (id === null || applicantId === null || receiverId === null || status === null || isRead === null) {
    throw new ApiError('好友申请响应格式不正确，请稍后重试。')
  }
  return {
    id,
    applicantId,
    receiverId,
    applyMessage: typeof item.applyMessage === 'string' ? item.applyMessage : '',
    status,
    isRead,
    createTime: typeof item.createTime === 'string' ? item.createTime : undefined
  }
}

function normalizeUser(value: unknown, fallbackId?: number): PublicUser {
  if (!value || typeof value !== 'object') throw new ApiError('用户信息响应格式不正确，请稍后重试。')
  const item = value as Record<string, unknown>
  const userId = asNumber(item.userId) ?? fallbackId
  if (userId === null || userId === undefined || typeof item.username !== 'string') {
    throw new ApiError('用户信息缺少必要标识，请联系后端补充 UserVo.userId 和 username。')
  }
  return {
    userId,
    username: item.username,
    nickname: typeof item.nickname === 'string' ? item.nickname : '',
    avatar: typeof item.avatar === 'string' ? item.avatar : '',
    gender: item.gender === 0 || item.gender === 1 ? item.gender : null,
    signature: typeof item.signature === 'string' ? item.signature : ''
  }
}

export async function getFriendList(pageNum: number, pageSize: number): Promise<PageResult<FriendRelation>> {
  const response = await request<unknown>(`/friend/list?pageNum=${pageNum}&pageSize=${pageSize}`)
  return normalizePage(response, normalizeRelation)
}

export async function deleteFriend(friendId: number): Promise<void> {
  await request<unknown>(`/friend/${friendId}`, { method: 'POST' })
}

export async function applyFriend(receiverId: number, applyMessage = ''): Promise<void> {
  const body: { receiverId: number; applyMessage?: string } = { receiverId }
  if (applyMessage.trim()) body.applyMessage = applyMessage.trim()
  await request<unknown>('/friend/apply', { method: 'POST', body })
}

export async function getFriendApplications(pageNum: number, pageSize: number): Promise<PageResult<FriendApplication>> {
  const response = await request<unknown>(`/friend/apply/list?pageNum=${pageNum}&pageSize=${pageSize}`)
  return normalizePage(response, normalizeApplication)
}

export async function handleFriendApplication(applicantId: number, status: 1 | 2): Promise<void> {
  await request<unknown>('/friend/apply/handle', {
    method: 'POST',
    body: { applicantId, status }
  })
}

export async function markApplicationsRead(): Promise<void> {
  await request<unknown>('/friend/apply/read', { method: 'POST' })
}

export async function findUserByUsername(username: string): Promise<PublicUser> {
  const response = await request<unknown>(`/user/username?username=${encodeURIComponent(username)}`)
  return normalizeUser(response)
}

export async function searchUsers(keyword: string, pageNum: number, pageSize: number): Promise<PageResult<PublicUser>> {
  const query = encodeURIComponent(keyword.trim())
  const response = await request<unknown>(`/user/name?name=${query}&pageNum=${pageNum}&pageSize=${pageSize}`)
  return normalizePage(response, (item) => normalizeUser(item))
}

export async function checkFriend(userId: number, friendId: number): Promise<boolean> {
  const response = await request<unknown>(`/friend/isFriend/${friendId}?userId=${userId}`)
  const relation = normalizeFriendStatus(response)
  if (relation === null) throw new ApiError('好友关系响应格式不正确，请稍后重试。')
  return relation
}

export async function getUserById(userId: number): Promise<PublicUser> {
  const response = await request<unknown>(`/user/${userId}`)
  return normalizeUser(response, userId)
}
