import { ApiError, request } from '@/api/http'
import type { ContentType, PrivateMessage, PrivateMessageStatus } from '@/types'

/** 后端 `PrivateMessageDto` 的内容类型：1 文本、2 图片、3 文件 */
export const TEXT_CONTENT_TYPE: ContentType = 1
export const IMAGE_CONTENT_TYPE: ContentType = 2
export const FILE_CONTENT_TYPE: ContentType = 3

/** 后端 `PrivateMessageDto.content` 的 @Length(max = 1024) */
export const MAX_MESSAGE_LENGTH = 1024

/** 后端离线消息接口只回溯 30 天（PrivateMessageServiceImpl 里的 minTime） */
export const OFFLINE_WINDOW_DAYS = 30

export const PRIVATE_STATUS_SENDING = 0
export const PRIVATE_STATUS_UNREAD = 1
export const PRIVATE_STATUS_READ = 2

function asNumber(value: unknown): number | null {
  return typeof value === 'number' && Number.isFinite(value) ? value : null
}

function normalizeContentType(value: unknown): ContentType {
  if (value === 2) return 2
  if (value === 3) return 3
  return 1
}

function normalizeStatus(value: unknown): PrivateMessageStatus {
  if (value === 0 || value === 1 || value === 2 || value === 3) return value
  // 后端 Java 枚举只定义了 0 和 1，缺省时按“已读”渲染更安全。
  return 2
}

function normalizeMessage(value: unknown): PrivateMessage | null {
  if (!value || typeof value !== 'object') return null

  const item = value as Record<string, unknown>
  const id = asNumber(item.id)
  const senderId = asNumber(item.senderId)
  const receiverId = asNumber(item.receiverId)

  // 实时推送的消息可能还没有落库主键，这里用 0 表示“未分配服务端 ID”。
  if (senderId === null || receiverId === null) return null

  return {
    id: id ?? 0,
    senderId,
    receiverId,
    contentType: normalizeContentType(item.contentType),
    content: typeof item.content === 'string' ? item.content : '',
    status: normalizeStatus(item.status),
    sendTime: typeof item.sendTime === 'string' ? item.sendTime : ''
  }
}

function toConversationId(value: unknown): number | null {
  if (typeof value === 'number' && Number.isFinite(value)) return value
  if (typeof value === 'string' && value.trim() !== '') {
    const parsed = Number(value)
    if (Number.isFinite(parsed)) return parsed
  }
  return null
}

function normalizeMessageList(value: unknown): PrivateMessage[] {
  if (!Array.isArray(value)) return []
  return value
    .map(normalizeMessage)
    .filter((item): item is PrivateMessage => item !== null)
}

/**
 * `POST /message/private`
 *
 * 后端只返回 `Result.ok()`（`code = 0`、没有 `data`），
 * 所以发送成功后必须依靠 WebSocket 推送或本地乐观消息来渲染气泡。
 */
export async function sendPrivateMessage(
  receiverId: number,
  content: string,
  contentType: ContentType = TEXT_CONTENT_TYPE
): Promise<void> {
  await request<unknown>('/message/private', {
    method: 'POST',
    body: { receiverId, contentType, content }
  })
}

/** `POST /message/private/read?friendId=` */
export async function readPrivateMessages(friendId: number): Promise<void> {
  await request<unknown>(`/message/private/read?friendId=${encodeURIComponent(String(friendId))}`, {
    method: 'POST'
  })
}

/**
 * `POST /message/private/offline`
 *
 * 后端 `PrivateMessageController.sendOfflineMessage(LocalDateTime lastTime)` 没有加
 * `@RequestParam`，Spring 会按参数名绑定，因此这里同时提交 `lastTime` 和
 * `minSendTime`（文档中使用的名字），两者取其一即可，多余的参数会被忽略。
 */
export async function fetchOfflineMessages(lastTime: string): Promise<PrivateMessage[]> {
  const query = `lastTime=${encodeURIComponent(lastTime)}&minSendTime=${encodeURIComponent(lastTime)}`
  const response = await request<unknown>(`/message/private/offline?${query}`, { method: 'POST' })

  // `sendOfflineMessage` 的返回类型是 Map<Long, List<PrivateMessage>>，
  // 但如果以后改成平铺数组，这里也能兼容，避免页面直接崩掉。
  if (Array.isArray(response)) return normalizeMessageList(response)

  if (!response || typeof response !== 'object') {
    throw new ApiError('离线消息响应格式不正确，请稍后重试。')
  }

  const grouped = response as Record<string, unknown>
  const result: PrivateMessage[] = []
  Object.keys(grouped).forEach(key => {
    if (toConversationId(key) === null) return
    result.push(...normalizeMessageList(grouped[key]))
  })

  return result
}

export function isReadStatus(status: PrivateMessageStatus): boolean {
  // 数据库定义 2 为已读；Java 枚举里 1 才表示已读，两者都视为已读。
  return status === 2
}
