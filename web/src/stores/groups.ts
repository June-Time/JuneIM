import { computed, ref, watch } from 'vue'
import { defineStore } from 'pinia'
import { ApiError } from '@/api/http'
import {
  GROUP_LIST_MAX_PAGES,
  GROUP_LIST_PAGE_SIZE,
  GROUP_ROLE_OWNER,
  addGroupMember,
  createGroup,
  deleteGroup,
  fetchGroupDetail,
  fetchGroupMembers,
  fetchMyGroupMemberships,
  fetchMyGroups,
  kickGroupMember,
  quitGroup,
  updateGroup
} from '@/api/group'
import type { CreateGroupPayload, UpdateGroupPayload } from '@/api/group'
import { getUserById } from '@/api/friend'
import { parseDateTime } from '@/utils/date'
import { readJson, writeJson } from '@/utils/storage'
import { useAuthStore } from '@/stores/auth'
import { useMessagesStore } from '@/stores/messages'
import type { GroupMemberVo, GroupRole, GroupVo, PublicUser } from '@/types'

const REGISTRY_PREFIX = 'june-im-groups:'
const REGISTRY_VERSION = 1

/**
 * 本地已知的群聊。
 *
 * 群列表来自后端 `GET /group/list`（`GroupServiceImpl.list`），它返回完整的 `GroupVo`，
 * 所以一次请求就能拿到群名、头像、简介、群主和成员数，不需要再逐个 `GET /group/{groupId}`。
 * 当前用户在群里的角色由 `GroupVo.ownerId` 与当前用户 ID 比对得出。
 *
 * 结果会写回 `localStorage`，下次进入页面先用缓存秒开，再静默刷新。
 * 后端 `GET /group/member/list/group`（`listByUserId`）只返回群成员关系、
 * 没有群资料，这里保留它作为 `/group/list` 不可用时的降级方案。
 */
export interface GroupSummary extends GroupVo {
  /** 当前用户在群里的角色，0 群主、1 成员 */
  role: GroupRole
  /** 是否已经成功拉到过群详情 */
  detailLoaded: boolean
  joinedAt: string
  lastMessageContent: string
  lastMessageSenderId: number
  lastMessageTime: string
  unreadCount: number
}

/** 群会话在左侧列表里的一行 */
export interface GroupConversationItem {
  groupId: number
  group: GroupSummary
  lastContent: string
  lastSenderId: number
  lastMessageTime: string
  unreadCount: number
}

interface RegistryPayload {
  version: number
  groups: GroupSummary[]
  /** 每个群最后同步历史的时间 */
  syncCursors: Record<string, string>
  /** 每个群最后已读的时间 */
  readCursors: Record<string, string>
  /** 是否曾经成功同步过群列表，用来区分"还没拉过"和"确实没有群" */
  hasSynced?: boolean
}

function emptySummary(groupId: number, role: GroupRole = 1): GroupSummary {
  return {
    id: groupId,
    groupName: '',
    avatar: '',
    description: '',
    ownerId: 0,
    memberCount: 0,
    role,
    detailLoaded: false,
    joinedAt: '',
    lastMessageContent: '',
    lastMessageSenderId: 0,
    lastMessageTime: '',
    unreadCount: 0
  }
}

function normalizeSummary(value: unknown): GroupSummary | null {
  if (!value || typeof value !== 'object') return null

  const item = value as Record<string, unknown>
  const id = typeof item.id === 'number' ? item.id : null
  if (id === null) return null

  return {
    id,
    groupName: typeof item.groupName === 'string' ? item.groupName : '',
    avatar: typeof item.avatar === 'string' ? item.avatar : '',
    description: typeof item.description === 'string' ? item.description : '',
    ownerId: typeof item.ownerId === 'number' ? item.ownerId : 0,
    memberCount: typeof item.memberCount === 'number' ? item.memberCount : 0,
    role: item.role === 0 ? GROUP_ROLE_OWNER : 1,
    detailLoaded: item.detailLoaded === true,
    joinedAt: typeof item.joinedAt === 'string' ? item.joinedAt : '',
    lastMessageContent: typeof item.lastMessageContent === 'string' ? item.lastMessageContent : '',
    lastMessageSenderId: typeof item.lastMessageSenderId === 'number' ? item.lastMessageSenderId : 0,
    lastMessageTime: typeof item.lastMessageTime === 'string' ? item.lastMessageTime : '',
    unreadCount: typeof item.unreadCount === 'number' ? item.unreadCount : 0
  }
}

export const useGroupsStore = defineStore('groups', () => {
  const authStore = useAuthStore()
  const messagesStore = useMessagesStore()

  const groups = ref<GroupSummary[]>([])
  /** 每个群最后一次同步历史的时间，供离线消息接口当 `lastTime` 用 */
  const lastSyncByGroup = ref<Record<string, string>>({})
  /** 每个群最后已读的消息时间，用于计算未读数并上报给后端 */
  const lastReadByGroup = ref<Record<string, string>>({})
  const membersByGroup = ref<Record<string, GroupMemberVo[]>>({})
  const profilesByUserId = ref<Record<string, PublicUser>>({})
  const isLoadingMembers = ref(false)
  const isSyncing = ref(false)
  /** 是否已经从 `GET /group/member/list/group` 成功拿到过群列表 */
  const hasSyncedGroupList = ref(false)
  const errorMessage = ref('')
  const actionError = ref('')
  const successMessage = ref('')

  let storageReady = false
  let membersVersion = 0

  const currentUserId = computed(() => authStore.userId)

  function registryKey(): string | null {
    const userId = currentUserId.value
    return typeof userId === 'number' ? `${REGISTRY_PREFIX}${userId}` : null
  }

  const conversations = computed<GroupConversationItem[]>(() => {
    return groups.value
      .map((group): GroupConversationItem => ({
        groupId: group.id,
        group,
        lastContent: group.lastMessageContent,
        lastSenderId: group.lastMessageSenderId,
        lastMessageTime: group.lastMessageTime,
        unreadCount: group.unreadCount
      }))
      .sort((a, b) => {
        const timeA = parseDateTime(a.lastMessageTime)?.getTime() ?? 0
        const timeB = parseDateTime(b.lastMessageTime)?.getTime() ?? 0
        if (timeA !== timeB) return timeB - timeA
        return b.groupId - a.groupId
      })
  })

  const ownedGroups = computed(() => groups.value.filter(group => group.role === GROUP_ROLE_OWNER))
  const totalUnread = computed(() => conversations.value.reduce((total, item) => total + item.unreadCount, 0))

  function hydrate(): void {
    storageReady = false
    const key = registryKey()
    if (!key) {
      groups.value = []
      lastSyncByGroup.value = {}
      lastReadByGroup.value = {}
      hasSyncedGroupList.value = false
      storageReady = true
      return
    }

    const cached = readJson<RegistryPayload | null>(key, null)
    if (cached && cached.version === REGISTRY_VERSION && Array.isArray(cached.groups)) {
      groups.value = cached.groups
        .map(normalizeSummary)
        .filter((item): item is GroupSummary => item !== null)
      lastSyncByGroup.value = cached.syncCursors || {}
      lastReadByGroup.value = cached.readCursors || {}
      hasSyncedGroupList.value = cached.hasSynced === true
    } else {
      groups.value = []
      lastSyncByGroup.value = {}
      lastReadByGroup.value = {}
      hasSyncedGroupList.value = false
    }

    storageReady = true
  }

  function persistNow(): void {
    if (!storageReady) return
    const key = registryKey()
    if (!key) return

    const payload: RegistryPayload = {
      version: REGISTRY_VERSION,
      groups: groups.value,
      syncCursors: { ...lastSyncByGroup.value },
      readCursors: { ...lastReadByGroup.value },
      hasSynced: hasSyncedGroupList.value
    }
    writeJson(key, payload)
  }

  let persistTimer: ReturnType<typeof window.setTimeout> | undefined

  /**
   * 预加载 30 天群消息时会逐条回填会话摘要，这里合并成一次写入，
   * 避免每条消息都触发一次 localStorage 序列化。
   */
  function persist(): void {
    if (!storageReady) return
    if (persistTimer !== undefined) return

    persistTimer = window.setTimeout(() => {
      persistTimer = undefined
      persistNow()
    }, 300)
  }

  function reset(): void {
    membersVersion += 1
    if (persistTimer !== undefined) {
      window.clearTimeout(persistTimer)
      persistTimer = undefined
    }
    groups.value = []
    lastSyncByGroup.value = {}
    lastReadByGroup.value = {}
    membersByGroup.value = {}
    profilesByUserId.value = {}
    isLoadingMembers.value = false
    isSyncing.value = false
    hasSyncedGroupList.value = false
    errorMessage.value = ''
    actionError.value = ''
    successMessage.value = ''
  }

  function findGroup(groupId: number): GroupSummary | undefined {
    return groups.value.find(group => group.id === groupId)
  }

  function groupName(groupId: number): string {
    const group = findGroup(groupId)
    return group?.groupName || `群聊 #${groupId}`
  }

  function isOwner(groupId: number): boolean {
    return findGroup(groupId)?.role === GROUP_ROLE_OWNER
  }

  function isMember(groupId: number): boolean {
    return groups.value.some(group => group.id === groupId)
  }

  /** 把群登记到本地列表（不存在就新建），用于会话列表与路由兜底。 */
  function ensureGroup(groupId: number, role: GroupRole = 1): GroupSummary {
    const existing = findGroup(groupId)
    if (existing) return existing

    const created = emptySummary(groupId, role)
    groups.value.push(created)
    persist()
    return created
  }

  function removeGroup(groupId: number): void {
    groups.value = groups.value.filter(group => group.id !== groupId)
    delete membersByGroup.value[String(groupId)]
    delete lastSyncByGroup.value[String(groupId)]
    delete lastReadByGroup.value[String(groupId)]
    // 同步清掉这个群的本地消息缓存，避免退出/被踢后还留着记录。
    messagesStore.dropGroupMessages(groupId)
    persist()
  }

  function applyGroupVo(groupId: number, groupVo: GroupVo): void {
    const target = ensureGroup(groupId)
    target.id = groupVo.id
    target.groupName = groupVo.groupName
    target.avatar = groupVo.avatar || ''
    target.description = groupVo.description || ''
    target.ownerId = groupVo.ownerId
    target.memberCount = groupVo.memberCount
    target.detailLoaded = true
    if (currentUserId.value !== undefined && groupVo.ownerId === currentUserId.value) {
      target.role = GROUP_ROLE_OWNER
    }
    persist()
  }

  /**
   * 用后端 `GET /group/list` 同步"我加入的群聊"。
   *
   * 1. 翻页拿到 `GroupVo` 列表，一次就拿到群名/头像/简介/群主/成员数，不用再补详情；
   * 2. 我的角色 = (`GroupVo.ownerId` === 当前用户 ID) ? 群主 : 成员；
   * 3. 服务端已经不认的群从本地剔除（同时清掉它的消息缓存），避免退出/被踢后还留着。
   */
  async function syncGroupList(): Promise<void> {
    errorMessage.value = ''
    isSyncing.value = true

    try {
      const list: GroupVo[] = []
      let page = 1
      let total = Number.POSITIVE_INFINITY

      while (page <= GROUP_LIST_MAX_PAGES) {
        const result = await fetchMyGroups(page, GROUP_LIST_PAGE_SIZE)
        list.push(...result.pageList)
        total = result.total

        if (result.pageList.length === 0 || list.length >= total) break
        page += 1
      }

      applyServerGroupList(list)
      hasSyncedGroupList.value = true
      persist()
    } catch (error) {
      // `/group/list` 不可用时降级到只返回成员关系的接口，至少保证会话列表能列出群。
      const recovered = await syncGroupListFallback()
      if (!recovered) {
        errorMessage.value = error instanceof ApiError ? error.message : '群聊列表加载失败，请稍后重试。'
        throw error
      }
    } finally {
      isSyncing.value = false
    }
  }

  /** 把服务端返回的群列表落到本地登记表，并剔除已经不在其中的群。 */
  function applyServerGroupList(list: GroupVo[]): void {
    const me = currentUserId.value
    const incoming = new Map<number, GroupVo>()
    list.forEach(item => incoming.set(item.id, item))

    groups.value
      .filter(group => !incoming.has(group.id))
      .map(group => group.id)
      .forEach(groupId => removeGroup(groupId))

    incoming.forEach(groupVo => {
      const summary = ensureGroup(groupVo.id, me !== undefined && groupVo.ownerId === me ? GROUP_ROLE_OWNER : 1)
      summary.groupName = groupVo.groupName
      summary.avatar = groupVo.avatar || ''
      summary.description = groupVo.description || ''
      summary.ownerId = groupVo.ownerId
      summary.memberCount = groupVo.memberCount
      summary.role = me !== undefined && groupVo.ownerId === me ? GROUP_ROLE_OWNER : 1
      summary.detailLoaded = true
      summary.joinedAt = summary.joinedAt || new Date().toISOString().slice(0, 19)
    })
  }

  /**
   * 降级方案：`GET /group/member/list/group` 只给 `groupId` + `role`，
   * 补上占位条目后再并发 `GET /group/{groupId}` 拉群资料。
   */
  async function syncGroupListFallback(): Promise<boolean> {
    try {
      const memberships: GroupMemberVo[] = []
      let page = 1
      let total = Number.POSITIVE_INFINITY

      while (page <= GROUP_LIST_MAX_PAGES) {
        const result = await fetchMyGroupMemberships(page, GROUP_LIST_PAGE_SIZE)
        memberships.push(...result.pageList)
        total = result.total

        if (result.pageList.length === 0 || memberships.length >= total) break
        page += 1
      }

      const roleByGroup = new Map<number, GroupRole>()
      memberships.forEach(member => {
        // 同一个群只会有一条成员关系；如果后端返回了重复数据，群主身份优先。
        const current = roleByGroup.get(member.groupId)
        roleByGroup.set(member.groupId, current === GROUP_ROLE_OWNER ? current : member.role)
      })

      const me = currentUserId.value
      groups.value
        .filter(group => !roleByGroup.has(group.id))
        .map(group => group.id)
        .forEach(groupId => removeGroup(groupId))

      roleByGroup.forEach((role, groupId) => {
        const summary = ensureGroup(groupId, role)
        summary.role = role
        // 详情拿不到时至少不要把 ownerId 当成自己。
        if (me !== undefined && role === GROUP_ROLE_OWNER) summary.ownerId = me
      })

      hasSyncedGroupList.value = true
      persist()
      await refreshMissingDetails(true)
      return true
    } catch {
      return false
    }
  }


  async function submitCreateGroup(payload: CreateGroupPayload): Promise<GroupSummary | null> {
    actionError.value = ''
    successMessage.value = ''

    try {
      const returned = await createGroup(payload)

      // 后端 `POST /group` 返回 `Result.ok()`，拿不到新群 ID；
      // 再拉一次"我加入的群聊"，用名字 + 群主身份定位刚建的群。
      await syncGroupList()
      const groupId = returned ?? findCreatedGroupId(payload.groupName)
      if (groupId === null) {
        actionError.value = '群聊已创建，但后端创建接口没有返回群 ID，本地也无法从群列表里定位新群，请在数据库确认后刷新列表。'
        return null
      }

      // `syncGroupList` 已经把群资料写进登记表了，这里只兜底补齐可能缺的字段。
      const summary = ensureGroup(groupId, GROUP_ROLE_OWNER)
      if (!summary.groupName) summary.groupName = payload.groupName
      if (!summary.avatar) summary.avatar = payload.avatar || ''
      if (!summary.description) summary.description = payload.description || ''
      persist()

      successMessage.value = `群聊「${summary.groupName || payload.groupName}」创建成功。`
      return summary
    } catch (error) {
      actionError.value = error instanceof ApiError ? error.message : '创建群聊失败，请稍后重试。'
      throw error
    }
  }

  /**
   * 在已同步的群列表里定位刚创建的群。
   * 优先取"我是群主 + 群名一致"的群，取不到再放宽到群名一致，最后退化为最新的群。
   */
  function findCreatedGroupId(groupName: string): number | null {
    const candidates = groups.value.filter(group => group.groupName === groupName)
    if (!candidates.length) return null

    const owned = candidates.filter(group => group.role === GROUP_ROLE_OWNER)
    const pool = owned.length ? owned : candidates
    return pool.reduce((latest, group) => (group.id > latest ? group.id : latest), pool[0].id)
  }

  async function submitUpdateGroup(payload: UpdateGroupPayload): Promise<void> {
    actionError.value = ''
    successMessage.value = ''

    try {
      await updateGroup(payload)
      await refreshGroup(payload.id)
      successMessage.value = '群资料已更新。'
    } catch (error) {
      actionError.value = error instanceof ApiError ? error.message : '更新群资料失败，请稍后重试。'
      throw error
    }
  }

  async function refreshGroup(groupId: number): Promise<void> {
    try {
      const detail = await fetchGroupDetail(groupId)
      applyGroupVo(groupId, detail)
    } catch (error) {
      // 群不存在（被解散）时直接从本地列表移除，避免会话列表里留下死条目。
      if (error instanceof ApiError && error.message.includes('群组不存在')) removeGroup(groupId)
      else throw error
    }
  }

  /**
   * 批量补全群详情。
   *
   * @param force 为 true 时连已有详情的群也重新拉一次（用于群名/头像可能被改的场景）
   */
  async function refreshMissingDetails(force = false): Promise<void> {
    const pending = groups.value
      .filter(group => force || !group.detailLoaded)
      .map(group => group.id)
    if (!pending.length) return

    await Promise.all(pending.map(async groupId => {
      try {
        await refreshGroup(groupId)
      } catch {
        // 单个群详情失败不影响其它群。
      }
    }))
  }

  /**
   * 打开群聊前调用：确认群详情 + 成员列表。
   * 非群成员访问时后端不会拦（`GroupServiceImpl.getById` 没有权限校验），
   * 所以这里只做展示，不额外造权限判断。
   */
  async function openGroup(groupId: number): Promise<void> {
    actionError.value = ''
    const group = ensureGroup(groupId)
    persist()

    await Promise.all([
      group.detailLoaded ? Promise.resolve() : refreshGroup(groupId).catch(() => undefined),
      loadMembers(groupId)
    ])
  }

  async function loadMembers(groupId: number, force = false): Promise<void> {
    const key = String(groupId)
    if (!force && membersByGroup.value[key]?.length) return

    const version = ++membersVersion
    isLoadingMembers.value = true
    errorMessage.value = ''

    try {
      const result = await fetchGroupMembers(groupId, 1)
      if (version !== membersVersion) return

      membersByGroup.value[key] = result.pageList
      const group = findGroup(groupId)
      if (group && result.total > 0) {
        group.memberCount = result.total
        persist()
      }
      await loadProfiles(result.pageList.map(member => member.userId))
    } catch (error) {
      if (version === membersVersion) {
        errorMessage.value = error instanceof ApiError ? error.message : '群成员加载失败，请稍后重试。'
      }
    } finally {
      if (version === membersVersion) isLoadingMembers.value = false
    }
  }

  async function loadProfiles(userIds: number[]): Promise<void> {
    const missing = [...new Set(userIds)].filter(userId => !profilesByUserId.value[String(userId)])
    if (!missing.length) return

    await Promise.all(missing.map(async userId => {
      try {
        const profile = await getUserById(userId)
        profilesByUserId.value[String(userId)] = profile
      } catch {
        // 拉不到资料就用 "用户 #id" 兜底。
      }
    }))
  }

  function profileOf(userId: number): PublicUser | undefined {
    return profilesByUserId.value[String(userId)]
  }

  function memberName(userId: number): string {
    const profile = profileOf(userId)
    if (profile?.nickname) return profile.nickname
    if (profile?.username) return profile.username

    const member = Object.values(membersByGroup.value)
      .flat()
      .find(item => item.userId === userId)
    return member?.groupNickname || `用户 #${userId}`
  }

  async function submitAddMember(groupId: number, userId: number): Promise<void> {
    actionError.value = ''
    successMessage.value = ''

    try {
      await addGroupMember(groupId, userId)
      await Promise.all([loadMembers(groupId, true), refreshGroup(groupId)])
      successMessage.value = `已把 ${memberName(userId)} 加入群聊。`
    } catch (error) {
      actionError.value = error instanceof ApiError ? error.message : '添加群成员失败，请稍后重试。'
      throw error
    }
  }

  async function submitKickMember(groupId: number, userId: number): Promise<void> {
    actionError.value = ''
    successMessage.value = ''

    try {
      await kickGroupMember(groupId, userId)
      const key = String(groupId)
      membersByGroup.value[key] = (membersByGroup.value[key] || []).filter(member => member.userId !== userId)
      await refreshGroup(groupId)
      successMessage.value = `已把 ${memberName(userId)} 移出群聊。`
    } catch (error) {
      actionError.value = error instanceof ApiError ? error.message : '移出群成员失败，请稍后重试。'
      throw error
    }
  }

  async function submitQuitGroup(groupId: number): Promise<void> {
    actionError.value = ''
    successMessage.value = ''

    try {
      await quitGroup(groupId)
      removeGroup(groupId)
      messagesStore.dropGroupMessages(groupId)
      successMessage.value = '已退出群聊。'
    } catch (error) {
      actionError.value = error instanceof ApiError ? error.message : '退出群聊失败，请稍后重试。'
      throw error
    }
  }

  async function submitDeleteGroup(groupId: number): Promise<void> {
    actionError.value = ''
    successMessage.value = ''

    try {
      await deleteGroup(groupId)
      removeGroup(groupId)
      messagesStore.dropGroupMessages(groupId)
      successMessage.value = '群聊已解散。'
    } catch (error) {
      actionError.value = error instanceof ApiError ? error.message : '解散群聊失败，请稍后重试。'
      throw error
    }
  }

  /** 记录某个群最后同步到的时间，下一次离线拉取从这里继续。 */
  function setLastSync(groupId: number, sendTime: string): void {
    const key = String(groupId)
    const current = parseDateTime(lastSyncByGroup.value[key])?.getTime() ?? 0
    const next = parseDateTime(sendTime)?.getTime() ?? 0
    if (next <= current) return

    lastSyncByGroup.value[key] = sendTime
    persist()
  }

  function lastSyncOf(groupId: number): string | undefined {
    return lastSyncByGroup.value[String(groupId)]
  }

  function markReadUntil(groupId: number, sendTime: string): void {
    const key = String(groupId)
    const current = parseDateTime(lastReadByGroup.value[key])?.getTime() ?? 0
    const next = parseDateTime(sendTime)?.getTime() ?? 0
    if (next <= current) return

    lastReadByGroup.value[key] = sendTime
    persist()
  }

  function lastReadOf(groupId: number): string | undefined {
    return lastReadByGroup.value[String(groupId)]
  }

  function isUnreadForMe(group: GroupSummary, sendTime: string): boolean {
    const cursor = parseDateTime(lastReadByGroup.value[String(group.id)])?.getTime()
    // 没有已读游标时，除自己发的以外都算未读。
    if (cursor === undefined) return true

    const time = parseDateTime(sendTime)?.getTime()
    return time !== undefined && time > cursor
  }

  /** 群会话摘要：由群消息 store 在收到/同步消息后回填。 */
  function setGroupActivity(
    groupId: number,
    activity: { content: string; senderId: number; sendTime: string; unreadDelta?: number }
  ): void {
    const group = findGroup(groupId)
    // 不在本地群列表里的消息直接忽略：要么是刚被移出的群，要么还没登记过。
    if (!group) return

    const current = parseDateTime(group.lastMessageTime)?.getTime() ?? 0
    const next = parseDateTime(activity.sendTime)?.getTime() ?? 0

    if (next >= current) {
      group.lastMessageContent = activity.content
      group.lastMessageSenderId = activity.senderId
      group.lastMessageTime = activity.sendTime
    }

    if (activity.unreadDelta) {
      group.unreadCount = Math.max(0, group.unreadCount + activity.unreadDelta)
    }

    persist()
  }

  function clearUnread(groupId: number): void {
    const group = findGroup(groupId)
    if (!group) return
    group.unreadCount = 0
    persist()
  }

  watch(() => authStore.userId, (userId, previous) => {
    if (userId === previous) return
    membersVersion += 1
    membersByGroup.value = {}
    profilesByUserId.value = {}
    if (typeof userId === 'number') hydrate()
    else reset()
  }, { flush: 'sync' })

  watch(() => authStore.isAuthenticated, (authenticated) => {
    if (!authenticated) reset()
  })

  hydrate()

  return {
    groups,
    conversations,
    ownedGroups,
    membersByGroup,
    isLoadingMembers,
    isSyncing,
    hasSyncedGroupList,
    errorMessage,
    actionError,
    successMessage,
    totalUnread,
    currentUserId,
    findGroup,
    groupName,
    isOwner,
    isMember,
    ensureGroup,
    removeGroup,
    persist,
    syncGroupList,
    submitCreateGroup,
    submitUpdateGroup,
    refreshGroup,
    refreshMissingDetails,
    openGroup,
    loadMembers,
    loadProfiles,
    profileOf,
    memberName,
    submitAddMember,
    submitKickMember,
    submitQuitGroup,
    submitDeleteGroup,
    setLastSync,
    lastSyncOf,
    markReadUntil,
    lastReadOf,
    isUnreadForMe,
    setGroupActivity,
    clearUnread
  }
})
