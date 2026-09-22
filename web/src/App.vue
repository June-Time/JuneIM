<template>
  <router-view v-slot="{ Component }">
    <transition name="page" mode="out-in">
      <component :is="Component" />
    </transition>
  </router-view>
</template>

<script setup lang="ts">
import { watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { useGroupMessagesStore } from '@/stores/groupMessages'
import { useGroupsStore } from '@/stores/groups'
import { useMessagesStore } from '@/stores/messages'
import { useSocketStore } from '@/stores/socket'

const authStore = useAuthStore()
const messagesStore = useMessagesStore()
const groupMessagesStore = useGroupMessagesStore()
const groupsStore = useGroupsStore()
const socketStore = useSocketStore()
const route = useRoute()
const router = useRouter()

watch(() => authStore.isAuthenticated, (isAuthenticated, wasAuthenticated) => {
  if (wasAuthenticated && !isAuthenticated && route.meta.requiresAuth) {
    void router.replace({ name: 'login', query: { redirect: route.fullPath } })
  }
})

watch(() => authStore.isAuthenticated, (isAuthenticated) => {
  if (isAuthenticated) {
    messagesStore.syncActiveConversation()
    groupMessagesStore.syncActiveGroup()
    socketStore.connect()
  } else {
    socketStore.disconnect()
  }
}, { immediate: true })

// access token 会自动续期，续期后需要用新 token 重新登录长连接。
watch(() => authStore.accessToken, () => {
  if (authStore.isAuthenticated) socketStore.reconnectWithCurrentToken()
})

// 页面从后台切回前台时，主动检查一次连接和离线消息。
let lastResumeSyncAt = 0

function handleVisibilityChange(): void {
  if (document.visibilityState !== 'visible') return
  if (!authStore.isAuthenticated) return

  if (!socketStore.isOnline) socketStore.connect()
  else socketStore.sendHeartbeat()

  const now = Date.now()
  if (now - lastResumeSyncAt < 5000) return
  lastResumeSyncAt = now
  messagesStore.syncActiveConversation()
  groupMessagesStore.syncActiveGroup()
  void groupsStore.syncGroupList()
}

document.addEventListener('visibilitychange', handleVisibilityChange)

window.setTimeout(() => {
  if (!socketStore.isOnline) socketStore.connect()
}, 3000)
</script>
