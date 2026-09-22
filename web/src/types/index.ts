export interface ApiResult<T> {
  code: number
  msg: string
  data: T | null
}

export interface AuthTokens {
  userId: number
  username: string
  accessToken: string
  refreshToken: string
}

export interface RefreshTokens {
  accessToken: string
  refreshToken: string
}

export interface UserSummary {
  userId?: number
  username?: string
  nickname?: string
  avatar?: string
  gender?: number
  signature?: string
}

export interface UserProfile {
  nickname: string
  avatar: string
  gender: number | null
  signature: string
}

export interface PasswordCredentials {
  oldPassword: string
  newPassword: string
  confirmPassword: string
}

export interface PublicUser extends UserProfile {
  userId: number
  username: string
}

export interface PageResult<T> {
  total: number
  pageList: T[]
}

/**
 * 消息内容类型，对应后端 `im_private_message.content_type`：
 * 1 文本、2 图片、3 文件。当前后端只校验文本，图片和文件在后续阶段接入。
 */
export type ContentType = 1 | 2 | 3

/**
 * 后端 `im_private_message.status`。
 * 注意：数据库脚本定义的是 0发送中、1未读、2已读、3失败，
 * 而 Java 枚举 `MessageStatusType` 只定义了 0未读、1已读。
 * 前端统一按下面的取值解析，未识别到的值按“已送达”处理。
 */
export type PrivateMessageStatus = 0 | 1 | 2 | 3

export interface PrivateMessage {
  id: number
  senderId: number
  receiverId: number
  contentType: ContentType
  content: string
  status: PrivateMessageStatus
  sendTime: string
}

/** 对应后端 `MessageType` 枚举 */
export type SocketFrameType = 0 | 1 | 2 | 3

export interface SocketFrame<T = unknown> {
  type: number
  data?: T
}

export type SocketStatus = 'idle' | 'connecting' | 'authenticating' | 'online' | 'offline'

/** 对应后端 `RoleConstant`：0 群主、1 普通成员 */
export type GroupRole = 0 | 1

/** 对应后端 `GroupVo` */
export interface GroupVo {
  id: number
  groupName: string
  avatar?: string
  description?: string
  ownerId: number
  memberCount: number
}

/**
 * 对应后端 `GroupMemberVo`。
 * 注意：后端只返回 `userNickname` 之外的关系字段，成员昵称/头像需要再查 `/user/{userId}`。
 */
export interface GroupMemberVo {
  id: number
  groupId: number
  userId: number
  role: GroupRole
  groupNickname?: string
}

/** 对应后端 `GroupMessage` 实体（`im_group_message`） */
export interface GroupMessage {
  id: number
  senderId: number
  groupId: number
  contentType: ContentType
  content: string
  status: PrivateMessageStatus
  sendTime: string
}


