<template>
  <aside class="app-rail" aria-label="主导航">
    <div class="brand-mark" aria-label="JuneIM">J</div>
    <nav class="rail-nav">
      <RouterLink
        class="rail-button"
        :class="{ 'rail-button--with-badge': totalUnread > 0 }"
        to="/workspace"
        :aria-label="messageLabel"
        title="消息"
      >
        <span aria-hidden="true">◈</span>
        <span v-if="totalUnread" class="rail-unread-badge" aria-hidden="true">{{ messageBadge }}</span>
      </RouterLink>
      <RouterLink class="rail-button rail-button--with-badge" to="/friends" :aria-label="contactLabel" title="联系人">
        <span aria-hidden="true">♧</span>
        <span v-if="friendsStore.unreadApplicationCount" class="rail-unread-badge" aria-hidden="true">{{ unreadLabel }}</span>
      </RouterLink>
      <RouterLink
        class="rail-button"
        :class="{ 'rail-button--with-badge': groupsStore.totalUnread > 0 }"
        to="/groups"
        :aria-label="groupLabel"
        title="群聊"
      >
        <span aria-hidden="true">#</span>
        <span v-if="groupsStore.totalUnread" class="rail-unread-badge" aria-hidden="true">{{ groupBadge }}</span>
      </RouterLink>
      <button class="rail-button" type="button" disabled aria-label="收藏功能即将上线" title="收藏功能即将上线">
        <span aria-hidden="true">☆</span>
      </button>
    </nav>
    <button class="rail-button rail-button--bottom" type="button" disabled aria-label="设置功能即将上线" title="设置功能即将上线">
      <span aria-hidden="true">⚙</span>
    </button>
  </aside>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useFriendsStore } from '@/stores/friends'
import { useGroupsStore } from '@/stores/groups'
import { useMessagesStore } from '@/stores/messages'

const friendsStore = useFriendsStore()
const groupsStore = useGroupsStore()
const messagesStore = useMessagesStore()

const unreadLabel = computed(() => friendsStore.unreadApplicationCount > 9 ? '9+' : String(friendsStore.unreadApplicationCount))
/** 消息角标同时包含私聊和群聊未读 */
const totalUnread = computed(() => messagesStore.totalUnread + groupsStore.totalUnread)
const messageBadge = computed(() => totalUnread.value > 99 ? '99+' : String(totalUnread.value))
const groupBadge = computed(() => groupsStore.totalUnread > 99 ? '99+' : String(groupsStore.totalUnread))
const contactLabel = computed(() => friendsStore.unreadApplicationCount
  ? `联系人，有 ${friendsStore.unreadApplicationCount} 条未读申请`
  : '联系人')
const messageLabel = computed(() => totalUnread.value
  ? `消息，有 ${totalUnread.value} 条未读`
  : '消息')
const groupLabel = computed(() => groupsStore.totalUnread
  ? `群聊，有 ${groupsStore.totalUnread} 条未读`
  : '群聊')
</script>
