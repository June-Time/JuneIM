import { computed, ref, watch } from 'vue'
import { defineStore } from 'pinia'
import { ApiError } from '@/api/http'
import {
  GROUP_OFFLINE_WINDOW_DAYS,
  MAX_GROUP_MESSAGE_LENGTH,
  fetchOfflineGroupMessages,
  readGroupMessages,
  sendGroupMessage
} from '@/api/group'
import { TEXT_CONTENT_TYPE } from '@/api/message'
import { parseDateTime } from '@/utils/date'
import { readJson, writeJson } from '@/utils/storage'
import { useAuthStore } from '@/stores/auth'
import { useGroupsStore } from '@/stores/groups'
import { useSocketStore } from '@/stores/socket'
import type { ContentType, GroupMessage } from '@/types'

/** 本地缓存的群消息上限，避免 localStorage 无限增长。 */
const MAX_CACHED_GROUPS = 40
const MAX_CACHED_MESSAGES = 300

const CACHE_PREFIX = 'june-im-group-messages:'
const PRELOAD_PREFIX = 'june-im-group-preload:'
/** 预加载结果的保鲜时间 */
const PRELOAD_FRESH_MS = 5 * 60 * 1000
const OFFLINE_WINDOW_MS = GROUP_OFFLINE_WINDOW_DAYS * 24 * 60 * 60 * 1000
/** 同一登录会话里只预加载一次 */
let preloadedThisSession = false

/** 界面上的群消息：后端 `GroupMessage` + 本地发送状态 */
export interface GroupChatMessage extends GroupMessage {
  localId: string
  localStatus: 'sending' | 'sent' | 'failed'
  errorMessage?: string
  /** 图片消息的压缩图地址，仅本地乐观气泡使用 */
  previewUrl?: string
}

interface CachedPayload {
  version: number
  messages: Record<string, GroupMessage[]>
}

function createLocalId(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }
  return `local-${Date.now()}-${Math.random().toString(16).slice(2, 10)}`
}

function previewOf(contentType: ContentType, content: string): string {
  if (contentType === 2) return '[图片]'
  if (contentType === 3) return '[文件]'
  return content
}

function compareMessage(a: GroupChatMessage, b: GroupChatMessage): number {
  const timeA = parseDateTime(a.sendTime)?.getTime() ?? 0
  const timeB = parseDateTime(b.sendTime)?.getTime() ?? 0
  if (timeA !== timeB) return timeA - timeB
  return a.id - b.id
}

export const useGroupMessagesStore = defineStore('groupMessages', () => {
  const authStore = useAuthStore()
  const groupsStore = useGroupsStore()
  const socketStore = useSocketStore()

  const activeGroupId = ref<number | null>(null)
  const messagesByGroup = ref<Record<string, GroupChatMessage[]>>({})
  const pendingList = ref<Record<string, GroupChatMessage[]>>({})
  const isSyncing = ref(false)
  const isSending = ref(false)
  const errorMessage = ref('')

  let storageReady = false
  let isPreloading = false
  let resetOnNextOnline = false
  const readTimers = new Map<string, ReturnType<typeof window.setTimeout>>()
  /** 乐观消息刚插入后，短时间内多同步几次，等后端把这条消息写进历史里 */
  const confirmTimers = new Map<string, ReturnType<typeof window.setTimeout>[]>()

  const currentUserId = computed(() => authStore.userId)

  const activeMessages = computed<GroupChatMessage[]>(() => {
    if (activeGroupId.value === null) return []
    return messagesByGroup.value[String(activeGroupId.value)] || []
  })

  const activePendingMessages = computed<GroupChatMessage[]>(() => {
    if (activeGroupId.value === null) return []
    return pendingList.value[String(activeGroupId.value)] || []
  })

  const unreadByGroup = computed<Record<string, number>>(() => {
    const result: Record<string, number> = {}
    groupsStore.conversations.forEach(item => {
      result[String(item.groupId)] = item.unreadCount
    })
    return result
  })

  const totalUnread = computed(() => groupsStore.totalUnread)
  const isSocketOnline = computed(() => socketStore.isOnline)

  function cacheKey(): string | null {
    const userId = currentUserId.value
    return typeof userId === 'number' ? `${CACHE_PREFIX}${userId}` : null
  }

  function preloadKey(): string | null {
    const userId = currentUserId.value
    return typeof userId === 'number' ? `${PRELOAD_PREFIX}${userId}` : null
  }

  /** 本地预加载结果是否还够新，够新就不必在重连时整体再拉一次。 */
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

    const next: Record<string, GroupChatMessage[]> = {}
    Object.keys(cached.messages || {}).forEach(groupId => {
      const list = Array.isArray(cached.messages[groupId]) ? cached.messages[groupId] : []
      next[groupId] = list.map(item => ({ ...item, localId: `srv-${item.id}`, localStatus: 'sent' }))
    })
    messagesByGroup.value = next
  }

  function persistCache(): void {
    if (!storageReady) return
    const key = cacheKey()
    if (!key) return

    const messages: Record<string, GroupMessage[]> = {}
    const ordered = groupsStore.conversations.slice(0, MAX_CACHED_GROUPS)

    ordered.forEach(item => {
      const list = messagesByGroup.value[String(item.groupId)] || []
      messages[String(item.groupId)] = list.slice(-MAX_CACHED_MESSAGES).map(message => ({
        id: message.id,
        senderId: message.senderId,
        groupId: message.groupId,
        contentType: message.contentType,
        content: message.content,
        status: message.status,
        sendTime: message.sendTime
      }))
    })

    const payload: CachedPayload = { version: 1, messages }
    writeJson(key, payload)
  }

  function reset(): void {
    readTimers.forEach(timer => window.clearTimeout(timer))
    readTimers.clear()
    confirmTimers.forEach(timers => timers.forEach(timer => window.clearTimeout(timer)))
    confirmTimers.clear()
    activeGroupId.value = null
    messagesByGroup.value = {}
    pendingList.value = {}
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

  function ensureGroupBucket(groupId: number): void {
    const key = String(groupId)
    if (!messagesByGroup.value[key]) messagesByGroup.value[key] = []
    if (!pendingList.value[key]) pendingList.value[key] = []
  }

  /** 退出 / 解散群聊后清掉本地消息 */
  function dropGroupMessages(groupId: number): void {
    const key = String(groupId)
    delete messagesByGroup.value[key]
    delete pendingList.value[key]

    const timers = confirmTimers.get(key)
    if (timers) {
      timers.forEach(timer => window.clearTimeout(timer))
      confirmTimers.delete(key)
    }

    persistCache()
  }

  function pushMessage(groupId: number, message: GroupChatMessage): boolean {
    ensureGroupBucket(groupId)
    const key = String(groupId)
    const list = messagesByGroup.value[key]

    // 服务端已分配 ID 的消息按 ID 去重。
    if (message.id > 0 && list.some(item => item.id === message.id)) return false

    // 自己发的消息：把乐观气泡替换成服务端版本。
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
        return true
      }
    }

    list.push(message)
    persistCache()
    return true
  }

  function queuePending(groupId: number, message: GroupChatMessage): void {
    ensureGroupBucket(groupId)
    const key = String(groupId)
    pendingList.value[key].push(message)
    if (!messagesByGroup.value[key].some(item => item.localStatus !== 'sent')) {
      messagesByGroup.value[key].push(message)
    }
  }

  function resolvePending(groupId: number, localId: string, failed: boolean, errorText = ''): void {
    ensureGroupBucket(groupId)
    const key = String(groupId)
    const pending = pendingList.value[key]
    const index = pending.findIndex(item => item.localId === localId)

    if (index >= 0) {
      if (failed) pending[index] = { ...pending[index], localStatus: 'failed', errorMessage: errorText }
      else pending.splice(index, 1)
    }

    const list = messagesByGroup.value[key]
    const localIndex = list.findIndex(item => item.localId === localId)
    if (localIndex >= 0) {
      if (failed) list[localIndex] = { ...list[localIndex], localStatus: 'failed', errorMessage: errorText }
      else list[localIndex] = { ...list[localIndex], localStatus: 'sent' }
    }
  }

  /**
   * 合并服务端历史。
   *
   * 后端 `GroupMessageProcessor` 只把消息推给"除自己以外"的成员，
   * 所以发送方不会收到自己的 WebSocket 回显，只能靠这里重新拉历史，
   * 把乐观气泡替换成带主键的服务端版本。
   *
   * 替换是**必须**的：乐观气泡用的是本地时间，服务端版本用的是落库时间，
   * 只要替换漏掉一次，同一个群里就会出现"同一个内容、两个不同时间"的两条气泡。
   */
  function mergeServerHistory(groupId: number, list: GroupMessage[]): number {
    if (!list.length) return 0

    ensureGroupBucket(groupId)
    const key = String(groupId)
    const existing = messagesByGroup.value[key]
    const me = currentUserId.value
    let added = 0

    list.forEach(message => {
      const byId = message.id > 0 ? existing.findIndex(item => item.id === message.id) : -1
      if (byId >= 0) return

      // 只在"我发的"消息上做乐观气泡替换，别人的消息不会有本地副本。
      // 不再限制 `item.localStatus !== 'sent'`：无论乐观气泡处于 sending / sent / failed，
      // 只要内容一致就认领它，避免漏替换后新旧两条同时留在列表里。
      const optimisticIndex = me !== undefined && message.senderId === me
        ? existing.findIndex(item =>
          item.id === 0
          && item.content === message.content
          && item.contentType === message.contentType
        )
        : -1

      if (optimisticIndex >= 0) {
        const localId = existing[optimisticIndex].localId
        existing[optimisticIndex] = { ...message, localId, localStatus: 'sent' }
        pendingList.value[key] = pendingList.value[key].filter(item => item.localId !== localId)
        return
      }

      existing.push({ ...message, localId: `srv-${message.id}`, localStatus: 'sent' })
      added += 1

      if (me !== undefined && message.senderId !== me && activeGroupId.value !== groupId) {
        const group = groupsStore.findGroup(groupId)
        if (group && groupsStore.isUnreadForMe(group, message.sendTime)) {
          groupsStore.setGroupActivity(groupId, {
            content: previewOf(message.contentType, message.content),
            senderId: message.senderId,
            sendTime: message.sendTime,
            unreadDelta: 1
          })
        }
      }
    })

    if (added > 0) {
      // 用这批消息里最晚的时间推进同步游标，不能假设后端返回的顺序。
      const newest = list.reduce((current, message) => {
        const currentTime = parseDateTime(current)?.getTime() ?? 0
        const messageTime = parseDateTime(message.sendTime)?.getTime() ?? 0
        return messageTime > currentTime ? message.sendTime : current
      }, '')
      if (newest) groupsStore.setLastSync(groupId, newest)
    }

    // 先替换、后清场、最后再排序，保证列表里既没有重复气泡，顺序也正确。
    const removed = pruneDuplicateLocalMessages(groupId)
    if (added > 0 || removed > 0) {
      existing.sort(compareMessage)
      persistCache()
    }

    return added
  }

  /**
   * 同一个群里，同一发送方的同一段内容，只应该保留一条。
   *
   * 服务端已经有对应记录（`id > 0`）时，所有 `id === 0` 的本地副本一律丢弃 ——
   * 它们只是"发送中"的占位气泡，服务端版本才是权威数据。
   * 这一层是兜底：即使某次替换因为时序问题漏掉了，也不会在界面上留下两条气泡。
   */
  function pruneDuplicateLocalMessages(groupId: number): number {
    const key = String(groupId)
    const list = messagesByGroup.value[key]
    if (!list || !list.length) return 0

    const serverKeys = new Set<string>()
    list.forEach(message => {
      if (message.id > 0) serverKeys.add(`${message.senderId}:${message.content}:${message.contentType}`)
    })
    if (!serverKeys.size) return 0

    const droppedIds = new Set<string>()
    const kept = list.filter(message => {
      if (message.id !== 0) return true
      if (message.localStatus === 'failed') return true
      if (!serverKeys.has(`${message.senderId}:${message.content}:${message.contentType}`)) return true

      droppedIds.add(message.localId)
      return false
    })

    if (!droppedIds.size) return 0

    messagesByGroup.value[key] = kept
    pendingList.value[key] = (pendingList.value[key] || []).filter(item => !droppedIds.has(item.localId))
    return droppedIds.size
  }

  function sinceFor(groupId: number): string {
    const lastSync = groupsStore.lastSyncOf(groupId)
    if (parseDateTime(lastSync)) return lastSync as string
    return new Date(Date.now() - OFFLINE_WINDOW_MS).toISOString().slice(0, 19)
  }

  async function syncGroup(groupId: number, silent = false): Promise<void> {
    ensureGroupBucket(groupId)
    if (!silent) isSyncing.value = true
    errorMessage.value = ''

    try {
      const list = await fetchOfflineGroupMessages(sinceFor(groupId))
      mergeServerHistory(groupId, list.filter(message => message.groupId === groupId))
    } catch (error) {
      if (!silent) {
        errorMessage.value = error instanceof ApiError ? error.message : '群消息同步失败，请稍后重试。'
      }
    } finally {
      if (!silent) isSyncing.value = false
    }
  }

  /** 登录后整体拉一次最近 30 天的群消息，让群会话列表有摘要和未读数。 */
  async function preloadGroupConversations(): Promise<void> {
    if (currentUserId.value === undefined) return
    if (isPreloading) return

    isPreloading = true
    try {
      const since = new Date(Date.now() - OFFLINE_WINDOW_MS).toISOString().slice(0, 19)
      const list = await fetchOfflineGroupMessages(since)
      const grouped = new Map<number, GroupMessage[]>()

      list.forEach(message => {
        const bucket = grouped.get(message.groupId)
        if (bucket) bucket.push(message)
        else grouped.set(message.groupId, [message])
      })

      grouped.forEach((messages, groupId) => {
        // 只处理本地已登记的群，避免给退出的群重新建条目。
        if (!groupsStore.isMember(groupId)) return
        mergeServerHistory(groupId, messages)
        refreshGroupSummary(groupId, messages)
      })

      preloadedThisSession = true
      const key = preloadKey()
      if (key) writeJson(key, { at: Date.now() })
    } catch {
      // 预加载失败不阻塞页面。
    } finally {
      isPreloading = false
    }
  }

  /** 用一段历史里最新的消息刷新左侧群会话摘要 */
  function refreshGroupSummary(groupId: number, messages: GroupMessage[]): void {
    const group = groupsStore.findGroup(groupId)
    if (!group || !messages.length) return

    const latest = messages.reduce((current, message) => {
      const currentTime = parseDateTime(current.sendTime)?.getTime() ?? 0
      const messageTime = parseDateTime(message.sendTime)?.getTime() ?? 0
      return messageTime > currentTime ? message : current
    })

    groupsStore.setGroupActivity(groupId, {
      content: previewOf(latest.contentType, latest.content),
      senderId: latest.senderId,
      sendTime: latest.sendTime
    })
  }

  async function openGroupConversation(groupId: number): Promise<void> {
    ensureGroupBucket(groupId)
    activeGroupId.value = groupId

    groupsStore.ensureGroup(groupId)
    groupsStore.clearUnread(groupId)

    void syncGroup(groupId, messagesByGroup.value[String(groupId)].length > 0)
    await groupsStore.openGroup(groupId)
    await markGroupRead(groupId)
  }

  function closeGroupConversation(): void {
    activeGroupId.value = null
  }

  /**
   * 标记群已读。
   *
   * 后端 `GroupMessageServiceImpl.read` 把 `lastReadTime` 写进 Redis，
   * 下一次拉离线消息时用来判定未读，所以这里上报当前群里最新一条消息的时间。
   */
  async function markGroupRead(groupId: number): Promise<void> {
    const list = messagesByGroup.value[String(groupId)] || []
    const latest = list.reduce<string | null>((current, message) => {
      if (!current) return message.sendTime
      const currentTime = parseDateTime(current)?.getTime() ?? 0
      const messageTime = parseDateTime(message.sendTime)?.getTime() ?? 0
      return messageTime > currentTime ? message.sendTime : current
    }, null)

    if (!latest) {
      groupsStore.clearUnread(groupId)
      return
    }

    groupsStore.markReadUntil(groupId, latest)
    groupsStore.clearUnread(groupId)

    try {
      await readGroupMessages(groupId, latest)
    } catch {
      // 已读上报失败不影响阅读，下次打开会重试。
    }
  }

  /** 连续收到多条群消息时合并成一次已读上报 */
  function scheduleGroupRead(groupId: number): void {
    const key = String(groupId)
    const existing = readTimers.get(key)
    if (existing !== undefined) window.clearTimeout(existing)

    readTimers.set(key, window.setTimeout(() => {
      readTimers.delete(key)
      void markGroupRead(groupId)
    }, 400))
  }

  /** 乐观气泡发出后，等服务端落库再同步几次（后端不会回推给发送方）。 */
  function scheduleConfirmSync(groupId: number): void {
    const key = String(groupId)
    const previous = confirmTimers.get(key)
    if (previous) previous.forEach(timer => window.clearTimeout(timer))

    const timers = [700, 2500].map(delay => window.setTimeout(() => {
      void syncGroup(groupId, true)
    }, delay))

    confirmTimers.set(key, timers)
  }

  /**
   * 发送群消息。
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
    const groupId = activeGroupId.value
    if (groupId === null) return
    if (!groupsStore.isMember(groupId)) return
    // 上一次发送还没结束就忽略这一次，避免同一个输入被 POST 两次。
    if (isSending.value) return

    const text = content.trim()
    if (!text) return
    if (text.length > MAX_GROUP_MESSAGE_LENGTH) {
      errorMessage.value = `消息内容不能超过 ${MAX_GROUP_MESSAGE_LENGTH} 个字符。`
      return
    }
    if (currentUserId.value === undefined) return

    const local: GroupChatMessage = {
      id: 0,
      senderId: currentUserId.value,
      groupId,
      contentType,
      content: text,
      status: 0,
      sendTime: new Date().toISOString().slice(0, 19),
      localId: createLocalId(),
      localStatus: 'sending',
      previewUrl
    }

    queuePending(groupId, local)
    isSending.value = true
    errorMessage.value = ''

    try {
      await sendGroupMessage(groupId, text, contentType)
      resolvePending(groupId, local.localId, false)
      groupsStore.setGroupActivity(groupId, {
        content: previewOf(contentType, text),
        senderId: local.senderId,
        sendTime: local.sendTime
      })
      scheduleConfirmSync(groupId)
    } catch (error) {
      const message = error instanceof ApiError ? error.message : '群消息发送失败，请稍后重试。'
      resolvePending(groupId, local.localId, true, message)
      errorMessage.value = message
    } finally {
      isSending.value = false
    }
  }

  async function retryMessage(localId: string): Promise<void> {
    const groupId = activeGroupId.value
    if (groupId === null) return
    if (isSending.value) return

    const key = String(groupId)
    const list = messagesByGroup.value[key] || []
    const target = list.find(item => item.localId === localId)
    if (!target || target.localStatus !== 'failed') return

    const updated: GroupChatMessage = {
      ...target,
      localStatus: 'sending',
      errorMessage: undefined,
      sendTime: new Date().toISOString().slice(0, 19)
    }
    messagesByGroup.value[key] = list.map(item => (item.localId === localId ? updated : item))

    const pending = pendingList.value[key]
    const index = pending.findIndex(item => item.localId === localId)
    if (index >= 0) pending[index] = updated
    else pending.push(updated)

    isSending.value = true
    errorMessage.value = ''

    try {
      await sendGroupMessage(groupId, updated.content, updated.contentType)
      resolvePending(groupId, localId, false)
      scheduleConfirmSync(groupId)
    } catch (error) {
      const message = error instanceof ApiError ? error.message : '群消息发送失败，请稍后重试。'
      resolvePending(groupId, localId, true, message)
      errorMessage.value = message
    } finally {
      isSending.value = false
    }
  }

  /** WebSocket 推来的群消息（`type = 3`） */
  function handleIncoming(message: GroupMessage): void {
    const me = currentUserId.value
    if (me === undefined) return

    // 不在本地群列表里的群消息忽略（可能已经被移出群聊）。
    if (!groupsStore.isMember(message.groupId)) return

    ensureGroupBucket(message.groupId)
    const appended = pushMessage(message.groupId, {
      ...message,
      localId: `srv-${message.id}`,
      localStatus: 'sent'
    })

    const isMine = message.senderId === me
    const isActive = activeGroupId.value === message.groupId

    if (appended) {
      const group = groupsStore.findGroup(message.groupId)
      const unreadDelta = !isMine && !isActive && group && groupsStore.isUnreadForMe(group, message.sendTime)
        ? 1
        : undefined

      groupsStore.setGroupActivity(message.groupId, {
        content: previewOf(message.contentType, message.content),
        senderId: message.senderId,
        sendTime: message.sendTime,
        unreadDelta
      })
      groupsStore.setLastSync(message.groupId, message.sendTime)
    }

    if (!isMine && isActive) scheduleGroupRead(message.groupId)
  }

  function syncActiveGroup(): void {
    if (activeGroupId.value === null) return
    void syncGroup(activeGroupId.value, true)
  }

  function messagesOf(groupId: number): GroupChatMessage[] {
    return messagesByGroup.value[String(groupId)] || []
  }

  function isGroupSynced(groupId: number): boolean {
    const lastSync = groupsStore.lastSyncOf(groupId)
    return parseDateTime(lastSync) !== null
  }

  watch(() => authStore.userId, (userId, previous) => {
    if (userId === previous) return
    if (typeof userId === 'number') hydrate()
    else reset()
  }, { flush: 'sync' })

  watch(() => authStore.isAuthenticated, (authenticated) => {
    if (!authenticated) reset()
  })

  watch(() => socketStore.lastGroupRevision, () => {
    const message = socketStore.lastGroupMessage
    if (message) handleIncoming(message)
  })

  watch(() => socketStore.status, (status) => {
    if (status !== 'online') return

    if (resetOnNextOnline) {
      resetOnNextOnline = false
      hydrate()
    }

    // 先同步"我加入的群聊"，拿到权威的群列表和我的角色，再补群详情。
    void groupsStore.syncGroupList()
    if (activeGroupId.value !== null) void syncGroup(activeGroupId.value, true)
    else if (!preloadedThisSession && !isPreloadFresh()) void preloadGroupConversations()
  })

  hydrate()

  return {
    activeGroupId,
    activeMessages,
    activePendingMessages,
    messagesByGroup,
    pendingList,
    unreadByGroup,
    totalUnread,
    isSyncing,
    isSending,
    errorMessage,
    isSocketOnline,
    currentUserId,
    openGroupConversation,
    closeGroupConversation,
    markGroupRead,
    sendMessage,
    retryMessage,
    syncActiveGroup,
    syncGroup,
    preloadGroupConversations,
    handleIncoming,
    dropGroupMessages,
    messagesOf,
    isGroupSynced
  }
})
