<template>
  <section class="conversation-panel" aria-label="会话列表">
    <header class="conversation-header">
      <div>
        <p class="eyebrow">YOUR SPACE</p>
        <h1>消息</h1>
      </div>
      <RouterLink class="icon-button" to="/friends" aria-label="去找联系人开始新会话" title="去找联系人开始新会话">
        <span aria-hidden="true">＋</span>
      </RouterLink>
    </header>

    <label class="search-box">
      <span aria-hidden="true">⌕</span>
      <input
        v-model="keyword"
        type="search"
        :placeholder="activeTab === 'groups' ? '搜索群聊名称' : '搜索联系人或消息内容'"
        aria-label="搜索会话"
        :disabled="!hasAnyConversation"
      />
    </label>

    <div class="conversation-tabs" role="tablist" aria-label="会话分类">
      <button
        class="conversation-tab"
        :class="{ 'conversation-tab--active': activeTab === 'private' }"
        type="button"
        role="tab"
        :aria-selected="activeTab === 'private'"
        @click="activeTab = 'private'"
      >
        私聊<span v-if="privateUnread" class="conversation-tab-count">{{ unreadTotalLabel }}</span>
      </button>
      <button
        class="conversation-tab"
        :class="{ 'conversation-tab--active': activeTab === 'groups' }"
        type="button"
        role="tab"
        :aria-selected="activeTab === 'groups'"
        @click="activeTab = 'groups'"
      >
        群聊<span v-if="groupUnread" class="conversation-tab-count">{{ groupUnreadLabel }}</span>
      </button>
    </div>

    <div v-if="activeTab === 'private' && !hasPrivateConversation" class="conversation-empty">
      <div class="empty-orbit" aria-hidden="true"><span>✦</span></div>
      <h2>还没有私聊</h2>
      <p>在联系人里选一位好友，发出第一条消息。</p>
    </div>

    <div v-else-if="activeTab === 'groups' && !groupsStore.groups.length" class="conversation-empty">
      <div class="empty-orbit" aria-hidden="true"><span>#</span></div>
      <h2>还没有群聊</h2>
      <p>创建一个群聊，把好友拉进来一起聊。</p>
      <RouterLink class="primary-button primary-button--compact" to="/groups">去创建群聊</RouterLink>
    </div>

    <div v-else-if="!filteredPrivate.length && activeTab === 'private'" class="conversation-empty">
      <div class="empty-orbit" aria-hidden="true"><span>⌕</span></div>
      <h2>没有匹配的私聊</h2>
      <p>换一个联系人昵称或消息关键词试试。</p>
    </div>

    <div v-else-if="!filteredGroups.length && activeTab === 'groups'" class="conversation-empty">
      <div class="empty-orbit" aria-hidden="true"><span>⌕</span></div>
      <h2>没有匹配的群聊</h2>
      <p>换一个群名称关键词试试。</p>
    </div>

    <nav v-else-if="activeTab === 'private'" class="conversation-list" aria-label="私聊会话">
      <RouterLink
        v-for="item in filteredPrivate"
        :key="item.friendId"
        class="conversation-item"
        :class="{ 'conversation-item--active': item.friendId === activePeerId }"
        :to="{ name: 'chat', params: { friendId: String(item.friendId) } }"
      >
        <div class="friend-avatar conversation-avatar">
          <img
            v-if="item.profile?.avatar && !avatarFailed[`peer-${item.friendId}`]"
            :src="item.profile.avatar"
            alt=""
            @error="markAvatarFailed(`peer-${item.friendId}`)"
          />
          <span v-else>{{ messagesStore.initial(item.profile, item.friendId) }}</span>
        </div>
        <div class="conversation-copy">
          <div class="conversation-line">
            <strong>{{ messagesStore.displayName(item.profile, item.friendId) }}</strong>
            <time>{{ formatListTime(item.lastMessageTime) }}</time>
          </div>
          <div class="conversation-line">
            <span class="conversation-preview">{{ previewPrivate(item) }}</span>
            <span v-if="item.unreadCount" class="unread-badge">{{ item.unreadCount > 99 ? '99+' : item.unreadCount }}</span>
          </div>
        </div>
      </RouterLink>
    </nav>

    <nav v-else class="conversation-list" aria-label="群聊会话">
      <RouterLink
        v-for="item in filteredGroups"
        :key="item.groupId"
        class="conversation-item"
        :class="{ 'conversation-item--active': item.groupId === activeGroupId }"
        :to="{ name: 'group-chat', params: { groupId: String(item.groupId) } }"
      >
        <div class="friend-avatar conversation-avatar group-avatar">
          <img
            v-if="item.group.avatar && !avatarFailed[`group-${item.groupId}`]"
            :src="item.group.avatar"
            alt=""
            @error="markAvatarFailed(`group-${item.groupId}`)"
          />
          <span v-else>{{ (item.group.groupName || '群').slice(0, 1).toUpperCase() }}</span>
        </div>
        <div class="conversation-copy">
          <div class="conversation-line">
            <strong>{{ item.group.groupName || `群聊 #${item.groupId}` }}</strong>
            <time>{{ formatListTime(item.lastMessageTime) }}</time>
          </div>
          <div class="conversation-line">
            <span class="conversation-preview">{{ previewGroup(item) }}</span>
            <span v-if="item.unreadCount" class="unread-badge">{{ item.unreadCount > 99 ? '99+' : item.unreadCount }}</span>
          </div>
        </div>
      </RouterLink>
    </nav>

    <footer class="conversation-footer">
      <span class="status-dot" :class="statusDotClass"></span>
      <span>{{ messagesStore.socketStatus === 'online' ? '实时连接正常' : socketLabel }}</span>
      <span class="footer-spacer"></span>
      <RouterLink class="text-button" to="/groups">群聊管理</RouterLink>
      <RouterLink class="text-button" to="/friends">联系人</RouterLink>
    </footer>
  </section>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { formatListTime } from '@/utils/date'
import { useGroupsStore } from '@/stores/groups'
import type { GroupConversationItem } from '@/stores/groups'
import { useMessagesStore } from '@/stores/messages'
import type { ConversationItem } from '@/stores/messages'
import { useSocketStore } from '@/stores/socket'

type Tab = 'private' | 'groups'

const messagesStore = useMessagesStore()
const groupsStore = useGroupsStore()
const socketStore = useSocketStore()
const route = useRoute()

const activeTab = ref<Tab>('private')
const keyword = ref('')
const avatarFailed = reactive<Record<string, boolean>>({})

const activePeerId = computed(() => {
  const value = route.params.friendId
  return typeof value === 'string' ? Number(value) : null
})

const activeGroupId = computed(() => {
  const value = route.params.groupId
  return typeof value === 'string' ? Number(value) : null
})

const hasPrivateConversation = computed(() => messagesStore.conversations.length > 0)
const hasAnyConversation = computed(() => hasPrivateConversation.value || groupsStore.groups.length > 0)
const privateUnread = computed(() => messagesStore.totalUnread)
const groupUnread = computed(() => groupsStore.totalUnread)

const unreadTotalLabel = computed(() => (privateUnread.value > 99 ? '99+' : String(privateUnread.value)))
const groupUnreadLabel = computed(() => (groupUnread.value > 99 ? '99+' : String(groupUnread.value)))

const filteredPrivate = computed(() => {
  const query = keyword.value.trim().toLowerCase()
  if (!query || activeTab.value !== 'private') return messagesStore.conversations

  return messagesStore.conversations.filter(item => {
    const name = messagesStore.displayName(item.profile, item.friendId).toLowerCase()
    const username = (item.profile?.username || '').toLowerCase()
    return name.includes(query)
      || username.includes(query)
      || item.lastContent.toLowerCase().includes(query)
  })
})

const filteredGroups = computed(() => {
  const query = keyword.value.trim().toLowerCase()
  if (!query || activeTab.value !== 'groups') return groupsStore.conversations

  return groupsStore.conversations.filter(item => {
    const name = (item.group.groupName || '').toLowerCase()
    return name.includes(query) || item.lastContent.toLowerCase().includes(query)
  })
})

const socketLabel = computed(() => {
  if (socketStore.status === 'connecting') return '正在连接…'
  if (socketStore.status === 'authenticating') return '正在校验身份…'
  if (socketStore.status === 'idle') return '实时连接未启动'
  return '实时连接已断开'
})

const statusDotClass = computed(() => (socketStore.isOnline ? '' : 'status-dot--warning'))

function markAvatarFailed(key: string): void {
  avatarFailed[key] = true
}

function previewPrivate(item: ConversationItem): string {
  const isMine = item.lastSenderId === messagesStore.currentUserId
  const body = item.lastContent || '（空消息）'
  return isMine ? `我：${body}` : body
}

function previewGroup(item: GroupConversationItem): string {
  const isMine = item.lastSenderId === messagesStore.currentUserId
  const body = item.lastContent || '还没有消息'
  if (isMine) return `我：${body}`
  return item.lastSenderId ? `${groupsStore.memberName(item.lastSenderId)}：${body}` : body
}
</script>
