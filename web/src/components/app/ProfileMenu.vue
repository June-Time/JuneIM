<template>
  <div ref="menuRoot" class="profile-menu">
    <RouterLink class="profile-identity" to="/profile" aria-label="打开个人资料" @click="closeMenu">
      <div class="profile-avatar" aria-hidden="true">
        <img v-if="avatarUrl && !avatarError" :src="avatarUrl" alt="" @error="avatarError = true" />
        <span v-else>{{ avatarLabel }}</span>
      </div>
      <div class="profile-copy">
        <strong>{{ displayName }}</strong>
        <span>{{ profileHint }}</span>
      </div>
    </RouterLink>
    <button
      class="icon-button icon-button--quiet"
      type="button"
      aria-label="打开个人菜单"
      aria-haspopup="menu"
      aria-controls="profile-popover"
      :aria-expanded="isOpen"
      title="个人菜单"
      @click="toggleMenu"
    >
      <span aria-hidden="true">•••</span>
    </button>

    <div v-if="isOpen" id="profile-popover" class="profile-popover" role="menu" aria-label="个人菜单">
      <button class="profile-action" type="button" role="menuitem" :disabled="isLoggingOut" @click="handleLogout">
        <span aria-hidden="true">↪</span>
        <span>{{ isLoggingOut ? '正在退出…' : '退出登录' }}</span>
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const authStore = useAuthStore()
const router = useRouter()
const menuRoot = ref<HTMLElement | null>(null)
const isOpen = ref(false)
const isLoggingOut = ref(false)
const avatarError = ref(false)
const displayName = computed(() => authStore.user?.nickname || authStore.username || '访客')
const avatarUrl = computed(() => authStore.user?.avatar || '')
const avatarLabel = computed(() => displayName.value.slice(0, 1).toUpperCase())
const profileHint = computed(() => authStore.isAuthenticated ? '已保存本地登录状态' : '登录后显示个人信息')

function toggleMenu(): void {
  if (isLoggingOut.value) return
  isOpen.value = !isOpen.value
}

function closeMenu(): void {
  isOpen.value = false
}

function handleDocumentPointerdown(event: PointerEvent): void {
  const target = event.target
  if (target instanceof Node && menuRoot.value && !menuRoot.value.contains(target)) closeMenu()
}

function handleKeydown(event: KeyboardEvent): void {
  if (event.key === 'Escape') closeMenu()
}

async function handleLogout(): Promise<void> {
  if (isLoggingOut.value) return
  isLoggingOut.value = true
  try {
    await authStore.logout()
    await router.replace({ name: 'login' })
  } finally {
    isLoggingOut.value = false
  }
}

onMounted(() => {
  document.addEventListener('pointerdown', handleDocumentPointerdown)
  document.addEventListener('keydown', handleKeydown)
})

onBeforeUnmount(() => {
  document.removeEventListener('pointerdown', handleDocumentPointerdown)
  document.removeEventListener('keydown', handleKeydown)
})
</script>
