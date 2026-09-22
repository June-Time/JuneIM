<template>
  <div class="app-shell" :class="{ 'app-shell--chat-open': isChatOpen }">
    <AppRail />
    <ConversationList />
    <main class="app-main">
      <RouterView />
    </main>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import AppRail from '@/components/app/AppRail.vue'
import ConversationList from '@/components/app/ConversationList.vue'

const route = useRoute()
// 移动端在小屏下用它切换"会话列表 / 聊天窗口"两屏。
const isChatOpen = computed(() => Boolean(route.params.friendId || route.params.groupId))
</script>
