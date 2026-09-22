import { computed, ref, watch } from 'vue'
import { defineStore } from 'pinia'
import { ApiError } from '@/api/http'
import {
  MAX_MESSAGE_LENGTH,
  TEXT_CONTENT_TYPE,
  fetchOfflineMessages,
  readPrivateMessages,
  sendPrivateMessage
} from '@/api/message'
import { getUserById } from '@/api/friend'
import { parseDateTime } from '@/utils/date'
import { readJson, writeJson } from '@/utils/storage'
import { useAuthStore } from '@/stores/auth'
import { useFriendsStore } from '@/stores/friends'
import { useSocketStore } from '@/stores/socket'
import type { ContentType, PrivateMessage, PublicUser, SocketStatus } from '@/types'

/** 本地缓存的会话数量上限，避免 localStorage 无限增长。 */
const MAX_CACHED_CONVERSATIONS = 60
/** 单个会话本地缓存的消息上限。 */
const MAX_CACHED_MESSAGES = 300
/** 后端离线消息窗口是 30 天（PrivateMessageServiceImpl.minTime） */
const OFFLINE_WINDOW_MS = 30 * 24 * 60 * 60 * 1000

const CACHE_PREFIX = 'june-im-messages:'
const PRELOAD_PREFIX = 'june-im-preload:'
/** 预加载结果的保鲜时间，超过就重新整体同步一次 */
const PRELOAD_FRESH_MS = 5 * 60 * 1000
/** 同一次登录会话里只预加载一次 */
let preloadedThisSession = false

/** 会话列表项：以好友为维度聚合出来的私聊会话 */
export interface ConversationItem {
  friendId: number
  profile?: PublicUser
  lastContent: string
  lastContentType: ContentType
  lastSenderId: number
  lastMessageTime: string
  unreadCount: number
  lastMessageId: number
}

/** 界面上的消息：后端字段 + 本地发送状态 */
export interface ChatMessage extends PrivateMessage {
  localId: string
  localStatus: 'sending' | 'sent' | 'failed'
  errorMessage?: string
  /** 图片消息的压缩图地址，仅本地乐观气泡使用 */
  previewUrl?: string
}

interface CachedPayload {
  version: number
  conversations: ConversationItem[]
  messages: Record<string, PrivateMessage[]>
}

function createLocalId(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }
  return `local-${Date.now()}-${Math.random().toString(16).slice(2, 10)}`
}

function normalizeProfile(value: unknown): PublicUser | null {
  if (!value || typeof value !== 'object') return null

  const item = value as Record<string, unknown>
  const userId = typeof item.userId === 'number' ? item.userId : null
  if (userId === null || typeof item.username !== 'string') return null

  return {
    userId,
    username: item.username,
    nickname: typeof item.nickname === 'string' ? item.nickname : '',
    avatar: typeof item.avatar === 'string' ? item.avatar : '',
    gender: item.gender === 0 || item.gender === 1 ? item.gender : null,
    signature: typeof item.signature === 'string' ? item.signature : ''
  }
}

function previewOf(contentType: ContentType, content: string): string {
  if (contentType === 2) return '[图片]'
  if (contentType === 3) return '[文件]'
  return content
}

function compareMessage(a: ChatMessage, b: ChatMessage): number {
  const timeA = parseDateTime(a.sendTime)?.getTime() ?? 0
  const timeB = parseDateTime(b.sendTime)?.getTime() ?? 0
  if (timeA !== timeB) return timeA - timeB
  return a.id - b.id
}

export const useMessagesStore = defineStore('messages', () => {
  const authStore = useAuthStore()
  const friendsStore = useFriendsStore()
  const socketStore = useSocketStore()

  const activePeerId = ref<number | null>(null)
  const conversationOrder = ref<number[]>([])
  const messagesByPeer = ref<Record<string, ChatMessage[]>>({})
  const unreadByPeer = ref<Record<string, number>>({})
  const pendingList = ref<Record<string, ChatMessage[]>>({})
  const lastSyncTimeByPeer = ref<Record<string, string>>({})
  const shiftedByPeer = ref<Record<string, boolean>>({})
  const isSyncing = ref(false)
  const isSending = ref(false)
  const errorMessage = ref('')

  let resetOnNextOnline = false
  let storageReady = false
  let isPreloading = false
  const readReceiptTimers = new Map<string, ReturnType<typeof window.setTimeout>>()

  const currentUserId = computed(() => authStore.userId)

  const conversations = computed<ConversationItem[]>(() => {
    const items = conversationOrder.value
      .map((friendId): ConversationItem | null => {
        const messages = messagesByPeer.value[String(friendId)] || []
        const pending = pendingList.value[String(friendId)] || []
        const latest = messages.length ? messages[messages.length - 1] : undefined
        const latestPending = pending.length ? pending[pending.length - 1] : undefined
        const fallback = latest || latestPending
        if (!fallback) return null

        return {
          friendId,
          profile: friendsStore.friends.find(item => item.friendId === friendId)?.profile,
          lastContent: previewOf(fallback.contentType, fallback.content),
          lastContentType: fallback.contentType,
          lastSenderId: fallback.senderId,
          lastMessageTime: fallback.sendTime,
          unreadCount: unreadByPeer.value[String(friendId)] || 0,
          lastMessageId: fallback.id
        }
      })
      .filter((item): item is ConversationItem => item !== null)

    items.sort((a, b) => {
      const timeA = parseDateTime(a.lastMessageTime)?.getTime() ?? 0
      const timeB = parseDateTime(b.lastMessageTime)?.getTime() ?? 0
      return timeB - timeA
    })

    return items
  })

  const activeMessages = computed<ChatMessage[]>(() => {
    if (activePeerId.value === null) return []
    return messagesByPeer.value[String(activePeerId.value)] || []
  })

  const activePendingMessages = computed<ChatMessage[]>(() => {
    if (activePeerId.value === null) return []
    return pendingList.value[String(activePeerId.value)] || []
  })

  const activeConversation = computed<ConversationItem | null>(() => {
    if (activePeerId.value === null) return null
    return conversations.value.find(item => item.friendId === activePeerId.value) || null
  })

  /** 会话活跃好友的资料：优先用好友列表，其次用会话里缓存过的资料 */
  const activeProfile = computed<PublicUser | null>(() => {
    if (activePeerId.value === null) return null
    const friendId = activePeerId.value
    return friendsStore.friends.find(item => item.friendId === friendId)?.profile
      || activeConversation.value?.profile
      || null
  })

  const totalUnread = computed(() => {
    return Object.keys(unreadByPeer.value)
      .reduce((total, key) => total + (unreadByPeer.value[key] || 0), 0)
  })

  const isActiveShifted = computed(() => {
    if (activePeerId.value === null) return false
    return shiftHintFor(activePeerId.value)
  })

  /** 只有好友之间才能发私聊（后端 PrivateMessageServiceImpl 也做同样校验） */
  const isActivePeerFriend = computed(() => {
    if (activePeerId.value === null) return false
    return friendsStore.isFriend(activePeerId.value)
  })

  const socketStatus = computed<SocketStatus>(() => socketStore.status)
  const isSocketOnline = computed(() => socketStore.isOnline)

  /** 群聊接口还没有群列表，先用占位分组，等后端补齐后再接真实数据。 */
  const groupConversations: ConversationItem[] = []

  function shiftHintFor(friendId: number): boolean {
    return Boolean(shiftedByPeer.value[String(friendId)])
  }

  function cacheKey(): string | null {
    const userId = currentUserId.value
    return typeof userId === 'number' ? `${CACHE_PREFIX}${userId}` : null
  }

  function preloadKey(): string | null {
    const userId = currentUserId.value
    return typeof userId === 'number' ? `${PRELOAD_PREFIX}${userId}` : null
  }

  /** 本地缓存是否足够新，够新就不必在启动时整体拉一次离线消息。 */
  function isPreloadFresh(): boolean {
    const key = preloadKey()
    if (!key) return false

    const stored = readJson<{ at?: number } | null>(key, null)
    return typeof stored?.at === 'number' && Date.now() - stored.at < PRELOAD_FRESH_MS
  }

  function loadFromStorage(): void {
    const key = cacheKey()
    if (!key) return

    const cached = readJson<CachedPayload | null>(key, null)
    if (!cached || cached.version !== 1) return

    const nextMessages: Record<string, ChatMessage[]> = {}
    Object.keys(cached.messages || {}).forEach(peerId => {
      const list = Array.isArray(cached.messages[peerId]) ? cached.messages[peerId] : []
      nextMessages[peerId] = list.map(item => ({ ...item, localId: `srv-${item.id}`, localStatus: 'sent' }))
    })

    messagesByPeer.value = nextMessages
    conversationOrder.value = Array.isArray(cached.conversations)
      ? cached.conversations.map(item => item.friendId).filter(id => typeof id === 'number')
      : Object.keys(nextMessages).map(Number)
    lastSyncTimeByPeer.value = Object.fromEntries(
      (cached.conversations || []).map(item => [String(item.friendId), item.lastMessageTime])
    )
  }

  function persistCache(): void {
    if (!storageReady) return
    const key = cacheKey()
    if (!key) return

    const ordered = conversations.value.slice(0, MAX_CACHED_CONVERSATIONS)
    const messages: Record<string, PrivateMessage[]> = {}
    ordered.forEach(item => {
      const list = messagesByPeer.value[String(item.friendId)] || []
      messages[String(item.friendId)] = list.slice(-MAX_CACHED_MESSAGES).map(message => ({
        id: message.id,
        senderId: message.senderId,
        receiverId: message.receiverId,
        contentType: message.contentType,
        content: message.content,
        status: message.status,
        sendTime: message.sendTime
      }))
    })

    const payload: CachedPayload = {
      version: 1,
      conversations: ordered.map(item => ({ ...item, unreadCount: 0 })),
      messages
    }

    writeJson(key, payload)
  }

  function reset(): void {
    readReceiptTimers.forEach(timer => window.clearTimeout(timer))
    readReceiptTimers.clear()
    activePeerId.value = null
    conversationOrder.value = []
    messagesByPeer.value = {}
    unreadByPeer.value = {}
    pendingList.value = {}
    lastSyncTimeByPeer.value = {}
    shiftedByPeer.value = {}
    isSyncing.value = false
    isSending.value = false
    errorMessage.value = ''
    resetOnNextOnline = true
  }

  function hydrate(): void {
    storageReady = false
    loadFromStorage()
    storageReady = true
  }

  function ensureConversation(friendId: number): void {
    if (!conversationOrder.value.includes(friendId)) conversationOrder.value.push(friendId)

    const key = String(friendId)
    if (!messagesByPeer.value[key]) messagesByPeer.value[key] = []
    if (!pendingList.value[key]) pendingList.value[key] = []
    if (unreadByPeer.value[key] === undefined) unreadByPeer.value[key] = 0
  }

  function pushMessage(friendId: number, message: ChatMessage): void {
    ensureConversation(friendId)
    const key = String(friendId)
    const list = messagesByPeer.value[key]

    // 服务端已分配 ID 的消息一律按 ID 去重。
    if (message.id > 0 && list.some(item => item.id === message.id)) return

    // 自己发的消息：把乐观气泡替换成服务端版本，避免出现两条。
    if (currentUserId.value !== undefined && message.senderId === currentUserId.value) {
      const index = list.findIndex(item =>
        item.localStatus !== 'sent'
        && item.content === message.content
        && item.contentType === message.contentType
      )
      if (index >= 0) {
        const localId = list[index].localId
        list[index] = { ...message, localId, localStatus: 'sent' }
        pendingList.value[key] = pendingList.value[key].filter(item => item.localId !== localId)
        persistCache()
        return
      }
    }

    list.push(message)
    persistCache()
  }

  function queuePending(friendId: number, message: ChatMessage): void {
    ensureConversation(friendId)
    pendingList.value[String(friendId)].push(message)
    if (!messagesByPeer.value[String(friendId)].some(item => item.localStatus !== 'sent')) {
      messagesByPeer.value[String(friendId)].push(message)
    }
  }

  function resolvePending(friendId: number, localId: string, failed: boolean, errorText = ''): void {
    ensureConversation(friendId)
    const pending = pendingList.value[String(friendId)]
    const index = pending.findIndex(item => item.localId === localId)

    if (index >= 0) {
      if (failed) {
        pending[index] = { ...pending[index], localStatus: 'failed', errorMessage: errorText }
      } else {
        pending.splice(index, 1)
      }
    }

    const list = messagesByPeer.value[String(friendId)]
    const localIndex = list.findIndex(item => item.localId === localId)
    if (localIndex >= 0) {
      if (failed) {
        list[localIndex] = { ...list[localIndex], localStatus: 'failed', errorMessage: errorText }
      } else {
        list[localIndex] = { ...list[localIndex], localStatus: 'sent' }
      }
    }

    if (!failed) persistCache()
  }

  async function ensureProfiles(): Promise<void> {
    const known = new Set(friendsStore.friends.map(item => item.friendId))
    const missing = conversationOrder.value.filter(friendId => !known.has(friendId))
    if (!missing.length) return

    await Promise.all(missing.map(async friendId => {
      try {
        const profile = normalizeProfile(await getUserById(friendId))
        if (!profile) return
        if (!friendsStore.friends.some(item => item.friendId === friendId)) {
          friendsStore.friends.push({ id: friendId, userId: currentUserId.value ?? 0, friendId, profile })
        }
      } catch {
        // 资料拉取失败不影响消息展示，会话列表会退化成 "用户 #id"。
      }
    }))
  }

  async function syncForPeer(friendId: number, silent = false): Promise<void> {
    ensureConversation(friendId)

    const lastSync: string | undefined = lastSyncTimeByPeer.value[String(friendId)]
    const fallbackSync = new Date(Date.now() - OFFLINE_WINDOW_MS).toISOString().slice(0, 19)
    const since = parseDateTime(lastSync) ? lastSync as string : fallbackSync

    if (!silent) isSyncing.value = true
    errorMessage.value = ''

    try {
      const list = await fetchOfflineMessages(since)
      // 后端是按好友分好组的，但这里不依赖分组 key，直接按收发双方重新归位，
      // 这样也兼容服务端将来改成返回平铺数组。
      mergeServerHistory(friendId, list.filter(message =>
        message.receiverId === friendId || message.senderId === friendId
      ))
    } catch (error) {
      if (!silent) {
        errorMessage.value = error instanceof ApiError ? error.message : '消息同步失败，请稍后重试。'
      }
    } finally {
      if (!silent) isSyncing.value = false
    }
  }

  /**
   * 登录后预加载最近 30 天的私聊，这样左侧会话列表不用逐个点开就能显示出来。
   * 后端目前只有按时间跨度的离线消息接口，所以只能用这个窗口整体拉一次。
   */
  async function preloadConversations(): Promise<void> {
    if (currentUserId.value === undefined) return
    if (isPreloading) return

    isPreloading = true
    errorMessage.value = ''

    try {
      const since = new Date(Date.now() - OFFLINE_WINDOW_MS).toISOString().slice(0, 19)
      const list = await fetchOfflineMessages(since)
      const me = currentUserId.value
      const groups = new Map<number, PrivateMessage[]>()

      list.forEach(message => {
        const peerId = message.senderId === me ? message.receiverId : message.senderId
        if (!peerId || peerId === me) return

        const bucket = groups.get(peerId)
        if (bucket) bucket.push(message)
        else groups.set(peerId, [message])
      })

      groups.forEach((messages, peerId) => {
        ensureConversation(peerId)
        mergeServerHistory(peerId, messages)
      })

      await ensureProfiles()
      preloadedThisSession = true
      const key = preloadKey()
      if (key) writeJson(key, { at: Date.now() })
    } catch {
      // 预加载失败不阻塞页面，用户打开具体会话时还会再同步一次。
    } finally {
      isPreloading = false
    }
  }

  function mergeServerHistory(friendId: number, list: PrivateMessage[]): void {
    if (!list.length) return

    ensureConversation(friendId)
    const key = String(friendId)
    const existing = messagesByPeer.value[key]
    const isMe = currentUserId.value
    let added = 0
    let statusChanged = false

    list.forEach(message => {
      const localIndex = message.id > 0 ? existing.findIndex(item => item.id === message.id) : -1

      if (localIndex >= 0) {
        // 后端没有已读回执推送，只能靠重新拉取离线消息来同步"我发出的消息"的已读状态。
        const target = existing[localIndex]
        const isMine = isMe !== undefined && message.senderId === isMe
        if (isMine && target.localStatus === 'sent' && target.status !== message.status) {
          existing[localIndex] = { ...target, status: message.status }
          statusChanged = true
        }
        return
      }

      // 认领本地的乐观气泡：不再要求 `localStatus !== 'sent'`，
      // 否则一个已经标记为"已发送"但还没拿到服务端主键的气泡会被漏掉，
      // 结果就是同一段内容出现两条气泡（一条本地时间、一条服务端时间）。
      const index = isMe !== undefined && message.senderId === isMe
        ? existing.findIndex(item => item.id === 0 && item.content === message.content)
        : -1

      if (index >= 0) {
        existing[index] = { ...message, localId: existing[index].localId, localStatus: 'sent' }
        return
      }

      existing.push({ ...message, localId: `srv-${message.id}`, localStatus: 'sent' })
      added += 1

      const row = activePeerId.value
      if (row !== friendId && isMe !== undefined && message.receiverId === isMe && message.status !== 2) {
        unreadByPeer.value[key] = (unreadByPeer.value[key] || 0) + 1
      }
    })

    // 服务端已经有记录时，同一发送方的同一段内容只保留一条，避免重复气泡。
    const serverKeys = new Set<string>()
    existing.forEach(message => {
      if (message.id > 0) serverKeys.add(`${message.senderId}:${message.content}`)
    })
    if (serverKeys.size) {
      const dropped = new Set<string>()
      const kept = existing.filter(message => {
        if (message.id !== 0) return true
        if (message.localStatus === 'failed') return true
        if (!serverKeys.has(`${message.senderId}:${message.content}`)) return true

        dropped.add(message.localId)
        return false
      })
      if (dropped.size) {
        messagesByPeer.value[key] = kept
        pendingList.value[key] = (pendingList.value[key] || []).filter(item => !dropped.has(item.localId))
      }
    }

    existing.sort(compareMessage)

    if (added > 0) {
      const newest = list.reduce((latest, message) => {
        const time = parseDateTime(message.sendTime)?.getTime() ?? 0
        return time > latest ? time : latest
      }, 0)
      const newestIso = new Date(newest).toISOString().slice(0, 19)
      const current = lastSyncTimeByPeer.value[key]
      const currentTime = parseDateTime(current)?.getTime() ?? 0
      if (newest > currentTime) lastSyncTimeByPeer.value[key] = newestIso

      const oldest = list.reduce((earliest, message) => {
        const time = parseDateTime(message.sendTime)?.getTime() ?? Number.MAX_SAFE_INTEGER
        return time < earliest ? time : earliest
      }, Number.MAX_SAFE_INTEGER)
      if (oldest <= new Date(Date.now() - OFFLINE_WINDOW_MS + 60 * 60 * 1000).getTime()) {
        shiftedByPeer.value[key] = true
      }
    }

    if (added > 0 || statusChanged) persistCache()
  }

  async function openConversation(friendId: number): Promise<void> {
    ensureConversation(friendId)
    activePeerId.value = friendId
    errorMessage.value = ''

    // 先展示本地缓存，再静默同步服务端，避免出现空白等待。
    void syncForPeer(friendId, messagesByPeer.value[String(friendId)].length > 0)
    await Promise.all([ensureProfiles(), markConversationRead(friendId)])
  }

  function closeConversation(): void {
    activePeerId.value = null
  }

  /**
   * 标记当前会话已读。
   * 后端 `read(friendId)` 会把 `sender_id = friendId 且 receiver_id = 当前用户` 的消息置为已读，
   * 接口是幂等的，所以这里每次都上报，保证发送方能拿到"已读"反馈。
   */
  async function markConversationRead(friendId: number): Promise<void> {
    const wasUnread = (unreadByPeer.value[String(friendId)] || 0) > 0
    unreadByPeer.value[String(friendId)] = 0

    try {
      await readPrivateMessages(friendId)
      const me = currentUserId.value
      const list = messagesByPeer.value[String(friendId)] || []
      messagesByPeer.value[String(friendId)] = list.map(message =>
        me !== undefined && message.receiverId === me && message.status !== 2
          ? { ...message, status: 2 }
          : message
      )
      if (wasUnread) persistCache()
    } catch {
      // 已读回执失败不影响阅读，下次打开会话会重试。
    }
  }

  /** 连续收到多条消息时合并成一次已读上报，避免刷接口。 */
  function scheduleReadReceipt(friendId: number): void {
    const key = String(friendId)
    const existing = readReceiptTimers.get(key)
    if (existing !== undefined) window.clearTimeout(existing)

    readReceiptTimers.set(key, window.setTimeout(() => {
      readReceiptTimers.delete(key)
      void markConversationRead(friendId)
    }, 400))
  }

  async function markRead(friendId: number): Promise<void> {
    await markConversationRead(friendId)
  }

  /**
   * 发送消息。
   *
   * @param content 文本内容，或图片/文件的 URL（上传接口返回的地址）
   * @param contentType 1 文本、2 图片、3 文件
   * @param previewUrl 图片的压缩图地址，仅用于本地乐观气泡先显示缩略图
   */
  async function sendMessage(
    content: string,
    contentType: ContentType = TEXT_CONTENT_TYPE,
    previewUrl?: string
  ): Promise<void> {
    const friendId = activePeerId.value
    if (friendId === null) return

    const text = content.trim()
    if (!text) return
    if (text.length > MAX_MESSAGE_LENGTH) {
      errorMessage.value = `消息内容不能超过 ${MAX_MESSAGE_LENGTH} 个字符。`
      return
    }
    if (currentUserId.value === undefined) return

    const local: ChatMessage = {
      id: 0,
      senderId: currentUserId.value,
      receiverId: friendId,
      contentType,
      content: text,
      status: 0,
      sendTime: new Date().toISOString().slice(0, 19),
      localId: createLocalId(),
      localStatus: 'sending',
      // 图片消息先显示压缩图，等真正从服务端同步回来再走原图
      previewUrl
    }

    queuePending(friendId, local)
    isSending.value = true
    errorMessage.value = ''

    try {
      await sendPrivateMessage(friendId, text, contentType)
      resolvePending(friendId, local.localId, false)
    } catch (error) {
      const message = error instanceof ApiError ? error.message : '消息发送失败，请稍后重试。'
      resolvePending(friendId, local.localId, true, message)
      errorMessage.value = message
    } finally {
      isSending.value = false
    }
  }

  async function retryMessage(localId: string): Promise<void> {
    const friendId = activePeerId.value
    if (friendId === null) return

    const key = String(friendId)
    const list = messagesByPeer.value[key] || []
    const target = list.find(item => item.localId === localId)
    if (!target || target.localStatus !== 'failed') return

    const updated: ChatMessage = { ...target, localStatus: 'sending', errorMessage: undefined, sendTime: new Date().toISOString().slice(0, 19) }
    messagesByPeer.value[key] = list.map(item => (item.localId === localId ? updated : item))

    const pending = pendingList.value[key]
    const pendingIndex = pending.findIndex(item => item.localId === localId)
    if (pendingIndex >= 0) pending[pendingIndex] = updated
    else pending.push(updated)

    isSending.value = true
    errorMessage.value = ''

    try {
      await sendPrivateMessage(friendId, updated.content, updated.contentType)
      resolvePending(friendId, localId, false)
    } catch (error) {
      const message = error instanceof ApiError ? error.message : '消息发送失败，请稍后重试。'
      resolvePending(friendId, localId, true, message)
      errorMessage.value = message
    } finally {
      isSending.value = false
    }
  }

  function handleIncoming(message: PrivateMessage): void {
    const me = currentUserId.value
    if (me === undefined) return

    const friendId = message.senderId === me ? message.receiverId : message.senderId
    if (!friendId || friendId === me) return

    ensureConversation(friendId)
    const isEcho = message.senderId === me
    pushMessage(friendId, { ...message, localId: `srv-${message.id}`, localStatus: 'sent' })

    const key = String(friendId)
    const isForMe = message.receiverId === me
    if (!isEcho && isForMe && activePeerId.value !== friendId && message.status !== 2) {
      unreadByPeer.value[key] = (unreadByPeer.value[key] || 0) + 1
    }
    if (isForMe && activePeerId.value === friendId) scheduleReadReceipt(friendId)

    const time = parseDateTime(message.sendTime)?.getTime() ?? 0
    const current = parseDateTime(lastSyncTimeByPeer.value[key])?.getTime() ?? 0
    if (time > current) lastSyncTimeByPeer.value[key] = message.sendTime

    persistCache()
  }

  function syncActiveConversation(): void {
    if (activePeerId.value === null) return
    void syncForPeer(activePeerId.value, true)
  }

  /**
   * 群聊的本地消息由 `stores/groupMessages.ts` 维护，私聊仓库里没有群会话，
   * 这里保留一个空实现，方便群聊逻辑在退出/解散群时统一调用，不需要额外判断。
   */
  function dropGroupMessages(groupId: number): void {
    void groupId
  }

  function displayName(profile?: PublicUser | null, fallbackId?: number): string {
    return profile?.nickname || profile?.username || (fallbackId ? `用户 #${fallbackId}` : '未命名用户')
  }

  function initial(profile?: PublicUser | null, fallbackId?: number): string {
    return displayName(profile, fallbackId).slice(0, 1).toUpperCase()
  }

  watch(() => authStore.userId, (userId, previous) => {
    if (userId === previous) return
    if (typeof userId === 'number') hydrate()
    else reset()
  }, { flush: 'sync' })

  watch(() => authStore.isAuthenticated, (authenticated) => {
    if (!authenticated) reset()
  })

  watch(() => friendsStore.friends.length, (length, previous) => {
    if (length > previous) void ensureProfiles()
  })

  watch(() => socketStore.lastFrameRevision, () => {
    const message = socketStore.lastPrivateMessage
    if (message) handleIncoming(message)
  })

  watch(() => socketStore.status, (status) => {
    // 断线重连成功后补齐这段时间里可能漏掉的消息。
    if (status !== 'online') return

    if (resetOnNextOnline) {
      resetOnNextOnline = false
      hydrate()
    }

    if (activePeerId.value !== null) void syncForPeer(activePeerId.value, true)
    else if (!preloadedThisSession && !isPreloadFresh()) void preloadConversations()
  })

  hydrate()

  return {
    activePeerId,
    conversations,
    groupConversations,
    activeMessages,
    activePendingMessages,
    activeConversation,
    activeProfile,
    totalUnread,
    isSyncing,
    isSending,
    errorMessage,
    socketStatus,
    isSocketOnline,
    isActiveShifted,
    shiftHintFor,
    isActivePeerFriend,
    currentUserId,
    openConversation,
    closeConversation,
    markRead,
    sendMessage,
    retryMessage,
    syncActiveConversation,
    dropGroupMessages,
    preloadConversations,
    displayName,
    initial
  }
})
