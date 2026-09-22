import { ApiError, request } from '@/api/http'
import { TEXT_CONTENT_TYPE } from '@/api/message'
import type { ContentType, GroupMemberVo, GroupMessage, GroupRole, GroupVo } from '@/types'

/** 后端 `GroupDto` / `GroupUpdateDto` 的 `@Size` 约束，前端提前拦一次。 */
export const GROUP_NAME_MIN_LENGTH = 4
export const GROUP_NAME_MAX_LENGTH = 10
export const GROUP_DESCRIPTION_MAX_LENGTH = 100
export const GROUP_AVATAR_MAX_LENGTH = 255

/** 后端 `GroupDto.content`（群名）以外的消息长度限制：`@Length(max = 1024)` */
export const MAX_GROUP_MESSAGE_LENGTH = 1024

/** 后端群离线消息只回溯 30 天（GroupMessageServiceImpl.minTime） */
export const GROUP_OFFLINE_WINDOW_DAYS = 30

/** 群成员列表分页大小（后端 `GroupMemberQuery` 要求 pageNum / pageSize 都 >= 1） */
export const GROUP_MEMBER_PAGE_SIZE = 100

/**
 * "我加入的群聊"分页大小。
 * 后端 `listByUserId` 没有对 pageSize 设上限，但一次拉太多没意义，这里按页翻完为止。
 */
export const GROUP_LIST_PAGE_SIZE = 100
/** 翻页保护，避免后端 total 异常时死循环 */
export const GROUP_LIST_MAX_PAGES = 20

/** 后端 `RoleConstant` */
export const GROUP_ROLE_OWNER: GroupRole = 0
export const GROUP_ROLE_MEMBER: GroupRole = 1

function asNumber(value: unknown): number | null {
  if (typeof value === 'number' && Number.isFinite(value)) return value
  // 后端 `Long` 在个别序列化配置下会变成字符串，这里一并兼容。
  if (typeof value === 'string' && value.trim() !== '') {
    const parsed = Number(value)
    if (Number.isFinite(parsed)) return parsed
  }
  return null
}

function asText(value: unknown): string {
  return typeof value === 'string' ? value : ''
}

function normalizeContentType(value: unknown): ContentType {
  if (value === 2) return 2
  if (value === 3) return 3
  return TEXT_CONTENT_TYPE
}

/** 对应后端 `MessageStatusType`：0 未读、1 已读（数据库脚本注释也一致）。 */
function normalizeStatus(value: unknown): GroupMessage['status'] {
  if (value === 0 || value === 1 || value === 2 || value === 3) return value
  return 0
}

function normalizeRole(value: unknown): GroupRole {
  return value === 0 ? GROUP_ROLE_OWNER : GROUP_ROLE_MEMBER
}

/** 对应后端 `GroupVo` */
export function normalizeGroup(value: unknown): GroupVo {
  if (!value || typeof value !== 'object') {
    throw new ApiError('群聊信息响应格式不正确，请稍后重试。')
  }

  const item = value as Record<string, unknown>
  const id = asNumber(item.id)
  if (id === null) throw new ApiError('群聊信息缺少 GroupVo.id，请联系后端补充。')

  return {
    id,
    groupName: asText(item.groupName),
    avatar: asText(item.avatar),
    description: asText(item.description),
    ownerId: asNumber(item.ownerId) ?? 0,
    memberCount: asNumber(item.memberCount) ?? 0
  }
}

/** 对应后端 `GroupMemberVo` */
export function normalizeGroupMember(value: unknown): GroupMemberVo | null {
  if (!value || typeof value !== 'object') return null

  const item = value as Record<string, unknown>
  const id = asNumber(item.id)
  const groupId = asNumber(item.groupId)
  const userId = asNumber(item.userId)
  if (id === null || groupId === null || userId === null) return null

  return {
    id,
    groupId,
    userId,
    role: normalizeRole(item.role),
    groupNickname: asText(item.groupNickname)
  }
}

/** 对应后端 `GroupMessage` 实体 */
export function normalizeGroupMessage(value: unknown): GroupMessage | null {
  if (!value || typeof value !== 'object') return null

  const item = value as Record<string, unknown>
  const senderId = asNumber(item.senderId)
  const groupId = asNumber(item.groupId)
  if (senderId === null || groupId === null) return null

  return {
    id: asNumber(item.id) ?? 0,
    senderId,
    groupId,
    contentType: normalizeContentType(item.contentType),
    content: asText(item.content),
    status: normalizeStatus(item.status),
    sendTime: asText(item.sendTime)
  }
}

function normalizeGroupMessageList(value: unknown): GroupMessage[] {
  if (!Array.isArray(value)) return []
  return value
    .map(normalizeGroupMessage)
    .filter((item): item is GroupMessage => item !== null)
}

export interface CreateGroupPayload {
  groupName: string
  avatar?: string
  description?: string
}

export interface UpdateGroupPayload extends CreateGroupPayload {
  id: number
}

/**
 * `POST /group`
 *
 * 当前后端只返回 `Result.ok()`，`data` 为 `null`，拿不到新建群的 `groupId`。
 * 因此这里返回 `null`，调用方需要在群列表里反查新群（或等后端返回群 ID）。
 */
export async function createGroup(payload: CreateGroupPayload): Promise<number | null> {
  const body: Record<string, string> = { groupName: payload.groupName }
  if (payload.avatar) body.avatar = payload.avatar
  if (payload.description) body.description = payload.description

  const response = await request<unknown>('/group', { method: 'POST', body })
  return asNumber(response)
}

/** `GET /group/{groupId}` → `GroupVo` */
export async function fetchGroupDetail(groupId: number): Promise<GroupVo> {
  const response = await request<unknown>(`/group/${encodeURIComponent(String(groupId))}`)
  return normalizeGroup(response)
}

/**
 * `GET /group/list?pageNum=&pageSize=`
 *
 * 后端 `GroupServiceImpl.list` 先取 `getGroupIdList(userId)`，再
 * `lambdaQuery().in(Group::getId, groupIdList).page(page)`，
 * 返回的 `pageList` 就是完整的 `GroupVo`：群名、头像、简介、群主、成员数一应俱全。
 *
 * 所以群列表**一次请求就够了**，不需要再逐个 `GET /group/{groupId}`。
 * 当前用户在群里的角色由 `GroupVo.ownerId` 与当前用户 ID 比对得出。
 *
 * 注意：`pageNum` / `pageSize` 没有 `@RequestParam` 也没有默认值，
 * Spring 按参数名绑定，不传会直接 400/500，所以必须显式带上。
 */
export async function fetchMyGroups(
  pageNum = 1,
  pageSize = GROUP_LIST_PAGE_SIZE
): Promise<{ total: number; pageList: GroupVo[] }> {
  const query = `pageNum=${encodeURIComponent(String(Math.max(1, pageNum)))}&pageSize=${encodeURIComponent(String(Math.max(1, pageSize)))}`
  const response = await request<unknown>(`/group/list?${query}`)

  if (!response || typeof response !== 'object') {
    throw new ApiError('群聊列表响应格式不正确，请稍后重试。')
  }

  const data = response as Record<string, unknown>
  const total = asNumber(data.total) ?? 0
  const rawList = Array.isArray(data.pageList) ? data.pageList : []

  const pageList: GroupVo[] = []
  rawList.forEach(item => {
    try {
      pageList.push(normalizeGroup(item))
    } catch {
      // 单条脏数据不能拖垮整个列表。
    }
  })

  return { total, pageList }
}

/** `PUT /group`（后端仅群主可调用，返回 `Result.ok()`，需要重新查询详情） */
export async function updateGroup(payload: UpdateGroupPayload): Promise<void> {
  const body: Record<string, string | number> = { id: payload.id, groupName: payload.groupName }
  if (payload.avatar) body.avatar = payload.avatar
  if (payload.description) body.description = payload.description

  await request<unknown>('/group', { method: 'PUT', body })
}

/** `DELETE /group/{groupId}`（后端仅群主可调用，同时会清空群成员关系） */
export async function deleteGroup(groupId: number): Promise<void> {
  await request<unknown>(`/group/${encodeURIComponent(String(groupId))}`, { method: 'DELETE' })
}

/**
 * `GET /group/member/list`
 *
 * 后端用的是 `GET` + `@RequestBody`，浏览器 `fetch` 允许 GET 带 body，
 * 所以这里必须显式传 body，改成 query 参数会 400。
 */
export async function fetchGroupMembers(
  groupId: number,
  pageNum = 1,
  pageSize = GROUP_MEMBER_PAGE_SIZE
): Promise<{ total: number; pageList: GroupMemberVo[] }> {
  const response = await request<unknown>('/group/member/list', {
    method: 'GET',
    body: { groupId, pageNum, pageSize }
  })

  if (!response || typeof response !== 'object') {
    throw new ApiError('群成员响应格式不正确，请稍后重试。')
  }

  const data = response as Record<string, unknown>
  const total = asNumber(data.total) ?? 0
  const rawList = Array.isArray(data.pageList) ? data.pageList : []

  return {
    total,
    pageList: rawList.map(normalizeGroupMember).filter((item): item is GroupMemberVo => item !== null)
  }
}

/** `POST /group/member`（仅群主可调用） */
export async function addGroupMember(groupId: number, userId: number): Promise<void> {
  await request<unknown>('/group/member', { method: 'POST', body: { groupId, userId } })
}

/** `DELETE /group/member/{groupId}`：当前登录用户退出群聊 */
export async function quitGroup(groupId: number): Promise<void> {
  await request<unknown>(`/group/member/${encodeURIComponent(String(groupId))}`, { method: 'DELETE' })
}

/** `DELETE /group/member`：群主踢出成员（body 为 `GroupMemberDeleteDto`） */
export async function kickGroupMember(groupId: number, kickedUserId: number): Promise<void> {
  await request<unknown>('/group/member', { method: 'DELETE', body: { groupId, kickedUserId } })
}

/**
 * `GET /group/member/list/group?pageNum=&pageSize=`
 *
 * 后端 `listByUserId(pageNum, pageSize)` 分页查询当前用户加入的群成员关系，
 * 返回 `PageResult`，`pageList` 里是 `GroupMemberVo`：
 * `{ id, groupId, userId, role, groupNickname }`。
 *
 * 注意两点：
 * 1. 这是**群成员关系**，不含群名/群头像/群主/人数，需要再调 `GET /group/{groupId}` 补详情；
 * 2. `pageNum` / `pageSize` 没有 `@Min` 校验也没有默认值，不传会直接 500，所以必须显式传。
 */
export async function fetchMyGroupMemberships(
  pageNum = 1,
  pageSize = GROUP_LIST_PAGE_SIZE
): Promise<{ total: number; pageList: GroupMemberVo[] }> {
  const query = `pageNum=${encodeURIComponent(String(Math.max(1, pageNum)))}&pageSize=${encodeURIComponent(String(Math.max(1, pageSize)))}`
  const response = await request<unknown>(`/group/member/list/group?${query}`)

  if (!response || typeof response !== 'object') {
    throw new ApiError('已加入群聊响应格式不正确，请稍后重试。')
  }

  const data = response as Record<string, unknown>
  const total = asNumber(data.total) ?? 0
  const rawList = Array.isArray(data.pageList) ? data.pageList : []

  return {
    total,
    pageList: rawList.map(normalizeGroupMember).filter((item): item is GroupMemberVo => item !== null)
  }
}

/** `POST /message/group`：发送群聊消息，后端只返回 `Result.ok()`，没有落库后的消息体。 */
export async function sendGroupMessage(
  groupId: number,
  content: string,
  contentType: ContentType = TEXT_CONTENT_TYPE
): Promise<void> {
  await request<unknown>('/message/group', {
    method: 'POST',
    body: { groupId, contentType, content }
  })
}

/**
 * `POST /message/group/offline?lastTime=`
 *
 * 后端 `sendOfflineMessage(LocalDateTime lastTime)` 没有 `@RequestParam`，Spring 按参数名绑定。
 * 注意：`lastTime` 为空时 MyBatis-Plus 的 `gt(null)` 会直接抛异常，所以这里必须传值。
 */
export async function fetchOfflineGroupMessages(lastTime: string): Promise<GroupMessage[]> {
  const query = `lastTime=${encodeURIComponent(lastTime)}`
  const response = await request<unknown>(`/message/group/offline?${query}`, { method: 'POST' })

  // 后端返回 `Map<Long, List<GroupMessage>>`，按群 ID 分组；这里拍平成数组，
  // 每条消息自带 `groupId`，兼容服务端以后改成平铺数组。
  if (Array.isArray(response)) return normalizeGroupMessageList(response)

  if (!response || typeof response !== 'object') {
    throw new ApiError('离线群消息响应格式不正确，请稍后重试。')
  }

  const grouped = response as Record<string, unknown>
  const result: GroupMessage[] = []
  Object.keys(grouped).forEach(key => {
    if (asNumber(key) === null) return
    result.push(...normalizeGroupMessageList(grouped[key]))
  })

  return result
}

/**
 * `POST /message/group/read?groupId=&lastReadTime=`
 *
 * 后端把 `lastReadTime` 写进 Redis Hash `im:group_message:read:{groupId}` 的当前用户字段，
 * 用于下次拉取离线消息时判定未读，所以这里上报最后一次已读的群消息时间。
 */
export async function readGroupMessages(groupId: number, lastReadTime: string): Promise<void> {
  const query = `groupId=${encodeURIComponent(String(groupId))}&lastReadTime=${encodeURIComponent(lastReadTime)}`
  await request<unknown>(`/message/group/read?${query}`, { method: 'POST' })
}
