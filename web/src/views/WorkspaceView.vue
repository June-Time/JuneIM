<template>
  <section class="workspace-view" aria-labelledby="workspace-title">
    <div class="workspace-topbar">
      <div class="workspace-context">
        <span class="context-icon" aria-hidden="true">◌</span>
        <div>
          <p class="eyebrow">JUNEIM WORKSPACE</p>
          <h2 id="workspace-title">选择一个会话开始</h2>
        </div>
      </div>
      <div class="workspace-actions">
        <RouterLink class="icon-button" to="/friends" aria-label="打开联系人" title="联系人">
          <span aria-hidden="true">⌕</span>
        </RouterLink>
        <RouterLink class="icon-button" to="/profile" aria-label="打开个人资料" title="个人资料">
          <span aria-hidden="true">•••</span>
        </RouterLink>
      </div>
    </div>
    <div class="workspace-empty">
      <div class="workspace-illustration" aria-hidden="true">
        <span class="illustration-spark illustration-spark--one">✦</span>
        <span class="illustration-spark illustration-spark--two">·</span>
        <div class="illustration-bubble illustration-bubble--back"></div>
        <div class="illustration-bubble illustration-bubble--front"><span>J</span></div>
      </div>
      <p class="eyebrow">A QUIET PLACE TO CONNECT</p>
      <h1>让对话从这里开始</h1>
      <p class="workspace-description">
        {{ hasConversations ? '从左侧选择一个会话继续聊天。' : '去联系人里选一位好友，发出第一条消息。' }}
      </p>
      <RouterLink class="primary-button" to="/friends">
        <span aria-hidden="true">＋</span>
        {{ hasConversations ? '发起新会话' : '去找联系人' }}
      </RouterLink>
    </div>
    <ProfileMenu />
  </section>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import ProfileMenu from '@/components/app/ProfileMenu.vue'
import { useMessagesStore } from '@/stores/messages'

const messagesStore = useMessagesStore()
const hasConversations = computed(() => messagesStore.conversations.length > 0)
</script>
