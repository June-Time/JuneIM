import { computed, ref, watch } from 'vue'
import { defineStore } from 'pinia'
import { ApiError } from '@/api/http'
import {
  applyFriend,
  checkFriend,
  deleteFriend,
  getFriendApplications,
  getFriendList,
  getUserById,
  handleFriendApplication,
  markApplicationsRead,
  searchUsers
} from '@/api/friend'
import type { FriendApplication, FriendRelation } from '@/api/friend'
import type { PublicUser } from '@/types'
import { useAuthStore } from '@/stores/auth'

const PAGE_SIZE = 20

export interface FriendItem extends FriendRelation {
  profile?: PublicUser
}

export interface SearchUserItem {
  profile: PublicUser
  isSelf: boolean
  isFriend: boolean | null
  relationError: string
  sent: boolean
  isApplying: boolean
}

export const useFriendsStore = defineStore('friends', () => {
  const authStore = useAuthStore()
  const friends = ref<FriendItem[]>([])
  const applications = ref<FriendApplication[]>([])
  const friendTotal = ref(0)
  const applicationTotal = ref(0)
  const friendPage = ref(0)
  const applicationPage = ref(0)
  const isLoadingFriends = ref(false)
  const isLoadingApplications = ref(false)
  const friendsError = ref('')
  const applicationsError = ref('')
  const searchResults = ref<SearchUserItem[]>([])
  const searchKeyword = ref('')
  const searchTotal = ref(0)
  const searchPage = ref(0)
  const searchError = ref('')
  const isSearching = ref(false)
  const actionError = ref('')
  let sessionVersion = 0
  let searchRequestVersion = 0
  const unreadApplicationCount = computed(() => applications.value.filter(item => item.status === 0 && item.isRead === 0).length)
  const hasMoreSearch = computed(() => searchResults.value.length < searchTotal.value)

  const friendIds = computed(() => new Set(friends.value.map(item => item.friendId)))

  function reset(): void {
    sessionVersion += 1
    searchRequestVersion += 1
    friends.value = []
    applications.value = []
    friendTotal.value = 0
    applicationTotal.value = 0
    friendPage.value = 0
    applicationPage.value = 0
    isLoadingFriends.value = false
    isLoadingApplications.value = false
    friendsError.value = ''
    applicationsError.value = ''
    searchResults.value = []
    searchKeyword.value = ''
    searchTotal.value = 0
    searchPage.value = 0
    searchError.value = ''
    isSearching.value = false
    actionError.value = ''
  }

  async function loadFriends(reset = true): Promise<void> {
    if (isLoadingFriends.value) return
    const version = sessionVersion
    isLoadingFriends.value = true
    friendsError.value = ''
    const page = reset ? 1 : friendPage.value + 1
    try {
      const result = await getFriendList(page, PAGE_SIZE)
      const items = await Promise.all(result.pageList.map(async relation => {
        try {
          return { ...relation, profile: await getUserById(relation.friendId) }
        } catch {
          return { ...relation }
        }
      }))
      if (version !== sessionVersion) return
      friends.value = reset ? items : [...friends.value, ...items]
      friendTotal.value = result.total
      friendPage.value = page
    } catch (error) {
      if (version === sessionVersion) {
        friendsError.value = error instanceof ApiError ? error.message : '好友列表加载失败，请稍后重试。'
      }
    } finally {
      if (version === sessionVersion) isLoadingFriends.value = false
    }
  }

  async function loadApplications(reset = true): Promise<void> {
    if (isLoadingApplications.value) return
    const version = sessionVersion
    isLoadingApplications.value = true
    applicationsError.value = ''
    const page = reset ? 1 : applicationPage.value + 1
    try {
      const result = await getFriendApplications(page, PAGE_SIZE)
      const items = await Promise.all(result.pageList.map(async application => {
        try {
          return { ...application, applicant: await getUserById(application.applicantId) }
        } catch {
          return application
        }
      }))
      if (version !== sessionVersion) return
      applications.value = reset ? items : [...applications.value, ...items]
      applicationTotal.value = result.total
      applicationPage.value = page
    } catch (error) {
      if (version === sessionVersion) {
        applicationsError.value = error instanceof ApiError ? error.message : '好友申请加载失败，请稍后重试。'
      }
    } finally {
      if (version === sessionVersion) isLoadingApplications.value = false
    }
  }

  function buildSearchItems(profiles: PublicUser[]): SearchUserItem[] {
    const currentUserId = authStore.userId
    return profiles.map(profile => {
      const isSelf = profile.userId === currentUserId
      if (isSelf) {
        return { profile, isSelf, isFriend: true, relationError: '', sent: false, isApplying: false }
      }
      return { profile, isSelf, isFriend: null, relationError: '', sent: false, isApplying: false }
    })
  }

  /**
   * The dedicated relation endpoint is backed by Redis on the server. When
   * that cache is temporarily unavailable, fall back to the authoritative
   * friend relation list before deciding whether an application is safe to
   * send. `undefined` means the fallback itself could not be completed.
   */
  async function findFriendInRelationList(friendId: number, version: number): Promise<boolean | undefined> {
    if (friends.value.some(item => item.friendId === friendId)) return true

    let page = 1
    let total = Number.POSITIVE_INFINITY
    try {
      while ((page - 1) * PAGE_SIZE < total) {
        const result = await getFriendList(page, PAGE_SIZE)
        if (version !== sessionVersion) return undefined

        if (result.pageList.some(item => item.friendId === friendId)) return true
        total = result.total
        if (result.pageList.length === 0) break
        page += 1
      }
      return false
    } catch {
      return undefined
    }
  }

  async function searchUser(keyword: string): Promise<void> {
    const version = sessionVersion
    const requestVersion = ++searchRequestVersion
    const query = keyword.trim()
    searchKeyword.value = query
    searchResults.value = []
    searchTotal.value = 0
    searchPage.value = 0
    searchError.value = ''
    actionError.value = ''
    if (!query) {
      searchError.value = '请输入用户名或昵称'
      return
    }
    isSearching.value = true
    try {
      const result = await searchUsers(query, 1, PAGE_SIZE)
      const items = buildSearchItems(result.pageList)
      if (version !== sessionVersion || requestVersion !== searchRequestVersion) return
      searchResults.value = items
      searchTotal.value = result.total
      searchPage.value = 1
    } catch (error) {
      if (version === sessionVersion && requestVersion === searchRequestVersion) {
        searchError.value = error instanceof ApiError ? error.message : '用户查询失败，请稍后重试。'
      }
    } finally {
      if (version === sessionVersion && requestVersion === searchRequestVersion) isSearching.value = false
    }
  }

  async function loadMoreSearch(): Promise<void> {
    if (isSearching.value || !searchKeyword.value || !hasMoreSearch.value) return
    const version = sessionVersion
    const requestVersion = searchRequestVersion
    isSearching.value = true
    searchError.value = ''
    try {
      const result = await searchUsers(searchKeyword.value, searchPage.value + 1, PAGE_SIZE)
      const items = buildSearchItems(result.pageList)
      if (version !== sessionVersion || requestVersion !== searchRequestVersion) return
      searchResults.value = [...searchResults.value, ...items]
      searchTotal.value = result.total
      searchPage.value += 1
    } catch (error) {
      if (version === sessionVersion && requestVersion === searchRequestVersion) {
        searchError.value = error instanceof ApiError ? error.message : '用户查询失败，请稍后重试。'
      }
    } finally {
      if (version === sessionVersion && requestVersion === searchRequestVersion) isSearching.value = false
    }
  }

  async function sendRequest(receiverId: number, message: string): Promise<void> {
    actionError.value = ''
    const result = searchResults.value.find(item => item.profile.userId === receiverId)
    if (!result || result.isSelf || result.isFriend === true || result.sent || result.isApplying) return
    const currentUserId = authStore.userId
    if (typeof currentUserId !== 'number' || !Number.isFinite(currentUserId)) {
      result.isFriend = null
      result.relationError = '暂无法确认关系'
      actionError.value = '暂无法确认好友关系，请重新登录后重试。'
      return
    }
    const version = sessionVersion
    result.relationError = ''
    result.isApplying = true
    let relationChecked = false
    try {
      const relation = await checkFriend(currentUserId, receiverId)
      if (version !== sessionVersion || authStore.userId !== currentUserId) return
      relationChecked = true
      if (relation) {
        result.isFriend = true
        result.relationError = ''
        result.sent = false
        return
      }
      await applyFriend(receiverId, message)
      if (version !== sessionVersion || authStore.userId !== currentUserId) return
      result.isFriend = false
      result.relationError = ''
      result.sent = true
    } catch (error) {
      if (version !== sessionVersion || authStore.userId !== currentUserId) return
      if (!relationChecked) {
        // `/friend/isFriend` is cache-backed. If Redis is temporarily down,
        // use the regular friend list to make a conservative decision. A
        // known friend is never sent an application; a complete list with no
        // match is safe to continue with the application request.
        const fallbackRelation = await findFriendInRelationList(receiverId, version)
        if (version !== sessionVersion || authStore.userId !== currentUserId) return
        if (fallbackRelation === true) {
          result.isFriend = true
          result.relationError = ''
          result.sent = false
          return
        }
        if (fallbackRelation === false) {
          try {
            await applyFriend(receiverId, message)
            if (version !== sessionVersion || authStore.userId !== currentUserId) return
            result.isFriend = false
            result.relationError = ''
            result.sent = true
            return
          } catch (applyError) {
            actionError.value = applyError instanceof ApiError ? applyError.message : '发送好友申请失败，请稍后重试。'
            throw applyError
          }
        }

        result.isFriend = null
        result.relationError = '暂无法确认关系'
        actionError.value = error instanceof ApiError ? error.message : '暂无法确认好友关系，请稍后重试。'
      } else {
        actionError.value = error instanceof ApiError ? error.message : '发送好友申请失败，请稍后重试。'
      }
      throw error
    } finally {
      if (version === sessionVersion) result.isApplying = false
    }
  }

  async function handleApplication(application: FriendApplication, status: 1 | 2): Promise<void> {
    actionError.value = ''
    const version = sessionVersion
    try {
      await handleFriendApplication(application.applicantId, status)
      if (version !== sessionVersion) return
      application.status = status
      if (status === 1) await loadFriends(true)
    } catch (error) {
      actionError.value = error instanceof ApiError ? error.message : '处理好友申请失败，请稍后重试。'
      throw error
    }
  }

  async function markRead(): Promise<void> {
    const version = sessionVersion
    try {
      await markApplicationsRead()
      if (version !== sessionVersion) return
      applications.value.forEach(item => { item.isRead = 1 })
    } catch {
      // A failed read marker should not block viewing applications.
    }
  }

  async function removeFriend(friendId: number): Promise<void> {
    actionError.value = ''
    const version = sessionVersion
    try {
      await deleteFriend(friendId)
      if (version !== sessionVersion) return
      friends.value = friends.value.filter(item => item.friendId !== friendId)
      friendTotal.value = Math.max(0, friendTotal.value - 1)
      const result = searchResults.value.find(item => item.profile.userId === friendId)
      if (result) {
        result.isFriend = false
        result.relationError = ''
        result.sent = false
        result.isApplying = false
      }
    } catch (error) {
      actionError.value = error instanceof ApiError ? error.message : '删除好友失败，请稍后重试。'
      throw error
    }
  }

  watch(() => authStore.userId, () => reset(), { flush: 'sync' })

  function isFriend(userId: number): boolean { return friendIds.value.has(userId) }

  return {
    friends,
    applications,
    friendTotal,
    applicationTotal,
    isLoadingFriends,
    isLoadingApplications,
    friendsError,
    applicationsError,
    searchResults,
    searchKeyword,
    searchTotal,
    searchPage,
    hasMoreSearch,
    searchError,
    isSearching,
    actionError,
    unreadApplicationCount,
    reset,
    loadFriends,
    loadApplications,
    searchUser,
    loadMoreSearch,
    sendRequest,
    handleApplication,
    markRead,
    removeFriend,
    isFriend
  }
})
