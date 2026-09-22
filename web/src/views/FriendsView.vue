<template>
  <section class="friends-view" aria-labelledby="friends-title">
    <header class="friends-topbar">
      <div><p class="eyebrow">YOUR PEOPLE</p><h1 id="friends-title">联系人</h1></div>
      <RouterLink class="icon-button" to="/workspace" aria-label="返回消息" title="返回消息"><span aria-hidden="true">↗</span></RouterLink>
    </header>

    <div class="friends-toolbar">
      <form class="friends-search" role="search" @submit.prevent="search">
        <span aria-hidden="true">⌕</span>
        <input v-model="searchKeyword" type="search" placeholder="按用户名或昵称查找朋友" aria-label="按用户名或昵称搜索用户" :disabled="friendsStore.isSearching" />
        <button class="search-submit" type="submit" :disabled="friendsStore.isSearching">{{ friendsStore.isSearching ? '查询中' : '搜索' }}</button>
      </form>
    </div>

    <div v-if="friendsStore.searchError" class="friends-feedback friends-feedback--error" role="alert">{{ friendsStore.searchError }}</div>
    <div v-if="friendsStore.isSearching && !friendsStore.searchResults.length" class="friends-state friends-state--search" role="status"><span class="button-spinner button-spinner--ink" aria-hidden="true"></span>正在查找用户…</div>
    <div v-else-if="friendsStore.searchKeyword && !friendsStore.searchResults.length && !friendsStore.searchError" class="friends-empty friends-empty--search"><div class="empty-orbit" aria-hidden="true">⌕</div><h2>没有找到匹配用户</h2><p>试试用户名或昵称中的其他关键词。</p></div>
    <div v-else-if="friendsStore.searchResults.length" class="search-result-list" aria-live="polite" :aria-busy="friendsStore.isSearching">
      <article v-for="item in friendsStore.searchResults" :key="item.profile.userId" class="search-result-card" :class="{ 'search-result-card--self': item.isSelf }">
        <div class="friend-avatar">
          <img v-if="item.profile.avatar && !avatarFailed[`search-${item.profile.userId}`]" :src="item.profile.avatar" alt="" @error="markAvatarFailed(`search-${item.profile.userId}`)" />
          <span v-else>{{ userInitial(item.profile) }}</span>
        </div>
        <div class="friend-copy">
          <strong>{{ displayName(item.profile) }}</strong>
          <span>@{{ item.profile.username }} · ID {{ item.profile.userId }}</span>
          <small v-if="item.profile.signature">{{ item.profile.signature }}</small>
          <span v-if="item.relationError" class="search-result-status search-result-status--error">{{ item.relationError }}</span>
        </div>
        <div class="search-result-action">
          <textarea v-model="applyMessages[item.profile.userId]" rows="1" maxlength="100" placeholder="申请备注（可选）" :aria-label="`给 ${displayName(item.profile)} 的好友申请备注`" :disabled="item.isApplying || !canSendRequest(item)" />
          <button class="primary-button" type="button" :disabled="item.isApplying || !canSendRequest(item)" @click="submitApplication(item)">{{ item.isApplying ? '发送中' : requestButtonLabel(item) }}</button>
        </div>
      </article>
      <button v-if="friendsStore.hasMoreSearch" class="load-more-button" type="button" :disabled="friendsStore.isSearching" @click="loadMoreSearch">{{ friendsStore.isSearching ? '加载中…' : '加载更多用户' }}</button>
    </div>

    <div class="friends-tabs" role="tablist" aria-label="联系人分类">
      <button class="friends-tab" :class="{ 'friends-tab--active': activeTab === 'friends' }" type="button" role="tab" :aria-selected="activeTab === 'friends'" @click="switchTab('friends')">我的好友 <span v-if="friendUnreadTotal" class="unread-badge">{{ friendUnreadBadge }}</span></button>
      <button class="friends-tab" :class="{ 'friends-tab--active': activeTab === 'applications' }" type="button" role="tab" :aria-selected="activeTab === 'applications'" @click="switchTab('applications')">好友申请 <span v-if="friendsStore.unreadApplicationCount" class="unread-badge">{{ friendsStore.unreadApplicationCount }}</span></button>
    </div>

    <div v-if="friendsStore.actionError" class="friends-feedback friends-feedback--error" role="alert">{{ friendsStore.actionError }}</div>
    <div v-if="successMessage" class="friends-feedback friends-feedback--success" role="status">{{ successMessage }}</div>

    <div v-if="activeTab === 'friends'" class="friends-panel" aria-live="polite" :aria-busy="friendsStore.isLoadingFriends">
      <div v-if="friendsStore.friendsError" class="friends-feedback friends-feedback--error" role="alert">{{ friendsStore.friendsError }} <button class="text-button" type="button" @click="loadFriends">重新加载</button></div>
      <div v-if="friendsStore.isLoadingFriends && !friendsStore.friends.length" class="friends-state" role="status"><span class="button-spinner button-spinner--ink" aria-hidden="true"></span>正在加载好友…</div>
      <div v-else-if="!friendsStore.friends.length" class="friends-empty"><div class="empty-orbit" aria-hidden="true">♧</div><h2>还没有好友</h2><p>在上方搜索用户名或昵称，发送第一条好友申请。</p></div>
      <div v-else class="friend-list">
        <article v-for="item in friendsStore.friends" :key="item.id" class="friend-card">
          <div class="friend-avatar"><img v-if="item.profile?.avatar && !avatarFailed[`friend-${item.friendId}`]" :src="item.profile.avatar" alt="" @error="markAvatarFailed(`friend-${item.friendId}`)" /><span v-else>{{ userInitial(item.profile, item.friendId) }}</span></div>
          <div class="friend-copy"><strong>{{ displayName(item.profile, item.friendId) }}<span v-if="unreadByFriend[item.friendId]" class="unread-badge unread-badge--inline">{{ unreadByFriend[item.friendId] > 99 ? '99+' : unreadByFriend[item.friendId] }}</span></strong><span>@{{ item.profile?.username || `用户${item.friendId}` }} · ID {{ item.friendId }}</span><small v-if="item.profile?.signature">{{ item.profile.signature }}</small></div>
          <div class="friend-card-actions">
            <RouterLink class="primary-button primary-button--compact" :to="{ name: 'chat', params: { friendId: String(item.friendId) } }">发消息</RouterLink>
            <button class="ghost-danger-button" type="button" :disabled="removingFriendId === item.friendId" @click="removeFriend(item.friendId)">{{ removingFriendId === item.friendId ? '删除中' : '删除' }}</button>
          </div>
        </article>
      </div>
      <button v-if="friendsStore.friends.length < friendsStore.friendTotal" class="load-more-button" type="button" :disabled="friendsStore.isLoadingFriends" @click="loadFriends(false)">{{ friendsStore.isLoadingFriends ? '加载中…' : '加载更多' }}</button>
    </div>

    <div v-else class="friends-panel" aria-live="polite" :aria-busy="friendsStore.isLoadingApplications">
      <div v-if="friendsStore.applicationsError" class="friends-feedback friends-feedback--error" role="alert">{{ friendsStore.applicationsError }} <button class="text-button" type="button" @click="loadApplications">重新加载</button></div>
      <div v-if="friendsStore.isLoadingApplications && !friendsStore.applications.length" class="friends-state" role="status"><span class="button-spinner button-spinner--ink" aria-hidden="true"></span>正在加载申请…</div>
      <div v-else-if="!friendsStore.applications.length" class="friends-empty"><div class="empty-orbit" aria-hidden="true">✦</div><h2>暂时没有好友申请</h2><p>收到新的申请后，会显示在这里。</p></div>
      <div v-else class="application-list">
        <article v-for="application in friendsStore.applications" :key="application.id" class="application-card" :class="{ 'application-card--unread': application.isRead === 0 }">
          <div class="friend-avatar"><img v-if="application.applicant?.avatar && !avatarFailed[`application-${application.applicantId}`]" :src="application.applicant.avatar" alt="" @error="markAvatarFailed(`application-${application.applicantId}`)" /><span v-else>{{ userInitial(application.applicant, application.applicantId) }}</span></div>
          <div class="friend-copy"><strong>{{ displayName(application.applicant, application.applicantId) }}</strong><span>@{{ application.applicant?.username || `用户${application.applicantId}` }} · {{ formatTime(application.createTime) }}</span><small>{{ application.applyMessage || '对方没有留下申请备注' }}</small></div>
          <div class="application-action"><span v-if="application.status !== 0" class="application-status">{{ applicationStatus(application.status) }}</span><template v-else><button class="primary-button primary-button--compact" type="button" :disabled="handlingApplicationId === application.id" @click="handleApplication(application, 1)">同意</button><button class="secondary-button secondary-button--compact" type="button" :disabled="handlingApplicationId === application.id" @click="handleApplication(application, 2)">拒绝</button></template></div>
        </article>
      </div>
      <button v-if="friendsStore.applications.length < friendsStore.applicationTotal" class="load-more-button" type="button" :disabled="friendsStore.isLoadingApplications" @click="loadApplications(false)">{{ friendsStore.isLoadingApplications ? '加载中…' : '加载更多' }}</button>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import type { FriendApplication } from '@/api/friend'
import type { PublicUser } from '@/types'
import type { SearchUserItem } from '@/stores/friends'
import { useFriendsStore } from '@/stores/friends'
import { useMessagesStore } from '@/stores/messages'
import { useAuthStore } from '@/stores/auth'

type Tab = 'friends' | 'applications'
const friendsStore = useFriendsStore()
const messagesStore = useMessagesStore()
const authStore = useAuthStore()
const activeTab = ref<Tab>('friends')
const searchKeyword = ref('')
const applyMessages = reactive<Record<number, string>>({})
const removingFriendId = ref<number | null>(null)
const handlingApplicationId = ref<number | null>(null)
const successMessage = ref('')
const avatarFailed = reactive<Record<string, boolean>>({})

/** 每个好友的未读私聊数，来自私聊会话列表（未读数存在内存里，刷新后由离线消息重新累计）。 */
const unreadByFriend = computed<Record<number, number>>(() => {
  const result: Record<number, number> = {}
  messagesStore.conversations.forEach(item => { result[item.friendId] = item.unreadCount })
  return result
})
const friendUnreadTotal = computed(() => messagesStore.totalUnread)
const friendUnreadBadge = computed(() => (friendUnreadTotal.value > 99 ? '99+' : String(friendUnreadTotal.value)))

function displayName(user?: PublicUser, fallbackId?: number): string { return user?.nickname || user?.username || (fallbackId ? `用户 #${fallbackId}` : '未命名用户') }
function userInitial(user?: PublicUser, fallbackId?: number): string { return displayName(user, fallbackId).slice(0, 1).toUpperCase() }
function markAvatarFailed(key: string): void { avatarFailed[key] = true }
function formatTime(value?: string): string { if (!value) return '刚刚'; const date = new Date(value); return Number.isNaN(date.getTime()) ? value : date.toLocaleDateString('zh-CN', { year: 'numeric', month: 'numeric', day: 'numeric' }) }
function applicationStatus(status: number): string { if (status === 1) return '已同意'; if (status === 2) return '已拒绝'; return '待处理' }
function canSendRequest(item: SearchUserItem): boolean { return !item.isSelf && item.isFriend !== true && !item.sent && !item.isApplying }
function requestButtonLabel(item: SearchUserItem): string { if (item.isSelf) return '这是你自己'; if (item.relationError) return '重试确认关系'; if (item.isFriend === true) return '已经是好友'; if (item.sent) return '已发送申请'; return '添加好友' }
function clearApplyMessages(): void { Object.keys(applyMessages).forEach(key => { delete applyMessages[Number(key)] }) }
async function search(): Promise<void> { clearApplyMessages(); successMessage.value = ''; await friendsStore.searchUser(searchKeyword.value) }
async function loadMoreSearch(): Promise<void> { await friendsStore.loadMoreSearch() }
async function submitApplication(item: SearchUserItem): Promise<void> { if (!canSendRequest(item)) return; successMessage.value = ''; try { await friendsStore.sendRequest(item.profile.userId, applyMessages[item.profile.userId] || ''); applyMessages[item.profile.userId] = ''; successMessage.value = item.isFriend === true ? '对方已经是好友。' : '好友申请已发送。' } catch { /* store exposes backend error */ } }
async function removeFriend(friendId: number): Promise<void> { if (removingFriendId.value !== null || !window.confirm('确定要删除这位好友吗？')) return; removingFriendId.value = friendId; successMessage.value = ''; try { await friendsStore.removeFriend(friendId); successMessage.value = '好友已删除。' } catch { /* store exposes backend error */ } finally { removingFriendId.value = null } }
async function handleApplication(application: FriendApplication, status: 1 | 2): Promise<void> { if (handlingApplicationId.value !== null) return; handlingApplicationId.value = application.id; successMessage.value = ''; try { await friendsStore.handleApplication(application, status); successMessage.value = status === 1 ? '已同意好友申请。' : '已拒绝好友申请。' } catch { /* store exposes backend error */ } finally { handlingApplicationId.value = null } }
async function loadFriends(reset = true): Promise<void> { await friendsStore.loadFriends(reset) }
async function loadApplications(reset = true): Promise<void> { await friendsStore.loadApplications(reset) }
async function switchTab(tab: Tab): Promise<void> { activeTab.value = tab; if (tab === 'applications') { await loadApplications(true); if (!friendsStore.applicationsError) await friendsStore.markRead() } else if (!friendsStore.friends.length) await loadFriends(true) }
onMounted(() => { void loadFriends() })

watch(() => authStore.userId, () => {
  searchKeyword.value = ''
  clearApplyMessages()
  successMessage.value = ''
  Object.keys(avatarFailed).forEach(key => { delete avatarFailed[key] })
}, { flush: 'sync' })
</script>
