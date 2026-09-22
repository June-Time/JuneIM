<template>
  <section class="chat-view" aria-labelledby="chat-peer-name">
    <header class="chat-topbar">
      <RouterLink class="icon-button chat-back" to="/workspace" aria-label="返回会话列表" title="返回会话列表">
        <span aria-hidden="true">←</span>
      </RouterLink>
      <div class="friend-avatar chat-peer-avatar">
        <img
          v-if="peerProfile?.avatar && !avatarFailed"
          :src="peerProfile.avatar"
          alt=""
          @error="avatarFailed = true"
        />
        <span v-else>{{ messagesStore.initial(peerProfile, peerId) }}</span>
      </div>
      <div class="chat-peer-copy">
        <h2 id="chat-peer-name">{{ messagesStore.displayName(peerProfile, peerId) }}</h2>
        <p>
          <span>@{{ peerProfile?.username || `用户${peerId}` }}</span>
          <span class="chat-peer-dot" aria-hidden="true">·</span>
          <span>ID {{ peerId }}</span>
        </p>
      </div>
      <span class="chat-connection" :class="{ 'chat-connection--offline': !messagesStore.isSocketOnline }">
        <span class="status-dot" :class="{ 'status-dot--warning': !messagesStore.isSocketOnline }" aria-hidden="true"></span>
        {{ messagesStore.isSocketOnline ? '实时在线' : '离线接收' }}
      </span>
      <RouterLink class="icon-button" to="/friends" aria-label="打开联系人" title="联系人">
        <span aria-hidden="true">♧</span>
      </RouterLink>
    </header>

    <div v-if="!isFriend" class="chat-notice" role="status">
      你们还不是好友，暂时无法发送消息。先去<RouterLink to="/friends">联系人</RouterLink>发送好友申请。
    </div>
    <div v-if="messagesStore.isActiveShifted" class="chat-notice chat-notice--muted" role="status">
      后端离线消息接口只回溯最近 30 天，更早的记录暂不可见。
    </div>
    <div v-if="messagesStore.errorMessage" class="chat-notice chat-notice--error" role="alert">
      {{ messagesStore.errorMessage }}
    </div>

    <div ref="scrollRef" class="chat-scroll" @scroll="handleScroll">
      <div v-if="messagesStore.isSyncing && !displayMessages.length" class="chat-state" role="status">
        <span class="button-spinner button-spinner--ink" aria-hidden="true"></span>
        <span>正在同步聊天记录…</span>
      </div>

      <div v-else-if="!displayMessages.length" class="chat-empty">
        <div class="empty-orbit" aria-hidden="true"><span>✦</span></div>
        <h3>还没有聊天记录</h3>
        <p>{{ emptyHint }}</p>
      </div>

      <ol v-else class="message-list">
        <li v-for="entry in renderList" :key="entry.key" class="message-entry">
          <div v-if="entry.separator" class="message-separator"><span>{{ entry.separator }}</span></div>
          <article
            v-if="entry.message"
            class="message-row"
            :class="entry.message.senderId === messagesStore.currentUserId ? 'message-row--mine' : 'message-row--theirs'"
          >
            <div v-if="entry.message.senderId !== messagesStore.currentUserId" class="friend-avatar message-avatar">
              <img
                v-if="peerProfile?.avatar && !avatarFailed"
                :src="peerProfile.avatar"
                alt=""
                @error="avatarFailed = true"
              />
              <span v-else>{{ messagesStore.initial(peerProfile, peerId) }}</span>
            </div>
            <div class="message-body">
              <div class="message-meta">
                <span class="message-owner">{{ entry.message.senderId === messagesStore.currentUserId ? '我' : messagesStore.displayName(peerProfile, peerId) }}</span>
                <span>{{ formatSeparator(entry.date) }}</span>
              </div>
              <div
                class="message-bubble"
                :class="{ 'message-bubble--sending': entry.message.localStatus === 'sending', 'message-bubble--failed': entry.message.localStatus === 'failed' }"
                :title="formatFullTime(entry.message.sendTime)"
              >
                <template v-if="entry.message.contentType === 1">{{ entry.message.content }}</template>
                <template v-else-if="entry.message.contentType === 2">
                  <a class="message-media-link" :href="entry.message.content" target="_blank" rel="noopener noreferrer">
                    <img class="message-image" :src="entry.message.previewUrl || entry.message.content" alt="图片消息" loading="lazy" />
                  </a>
                </template>
                <template v-else>
                  <a class="message-file-link" :href="entry.message.content" target="_blank" rel="noopener noreferrer">
                    <span aria-hidden="true">▤</span>
                    <span>{{ fileNameOf(entry.message.content) }}</span>
                  </a>
                </template>
              </div>
              <div class="message-foot">
                <template v-if="entry.message.localStatus === 'sending'">
                  <span class="button-spinner button-spinner--ink button-spinner--tiny" aria-hidden="true"></span>
                  <span>发送中</span>
                </template>
                <template v-else-if="entry.message.localStatus === 'failed'">
                  <span class="message-failed-text">{{ entry.message.errorMessage || '发送失败' }}</span>
                  <button class="text-button text-button--danger" type="button" @click="messagesStore.retryMessage(entry.message.localId)">重试</button>
                </template>
                <template v-else-if="entry.message.senderId === messagesStore.currentUserId">
                  <span>{{ isReadByPeer(entry.message) ? '已读' : '已送达' }}</span>
                </template>
              </div>
            </div>
          </article>
        </li>
      </ol>

      <button
        v-if="showJumpButton"
        class="chat-jump-button"
        type="button"
        @click="scrollToBottom(true)"
      >↓ 回到最新消息</button>
    </div>

    <footer class="chat-composer">
      <div v-if="upload.uploadError.value" class="composer-notice composer-notice--error" role="alert">
        {{ upload.uploadError.value }}
        <button class="text-button" type="button" @click="upload.clearError()">知道了</button>
      </div>

      <form class="composer-form" @submit.prevent="handleSubmit" @paste="handlePaste" @dragover.prevent @drop="handleDrop">
        <div class="composer-attach">
          <button
            class="icon-button composer-attach-button"
            type="button"
            :disabled="!canSend || upload.isUploading.value"
            :aria-label="isFriend ? '发送图片' : '需要先成为好友才能发送图片'"
            title="发送图片"
            @click="sendImage"
          >
            <span aria-hidden="true">▣</span>
          </button>
          <button
            class="icon-button composer-attach-button"
            type="button"
            :disabled="!canSend || upload.isUploading.value"
            aria-label="发送文件"
            title="发送文件"
            @click="sendFile"
          >
            <span aria-hidden="true">▤</span>
          </button>
        </div>
        <textarea
          ref="composerRef"
          v-model="draft"
          class="composer-input"
          rows="1"
          :maxlength="MAX_MESSAGE_LENGTH"
          :placeholder="upload.isUploading.value ? `正在上传 ${upload.uploadingName.value}…` : composerPlaceholder"
          :disabled="!canSend || upload.isUploading.value"
          :aria-label="`给 ${messagesStore.displayName(peerProfile, peerId)} 发送消息`"
          @input="autoResize"
          @keydown="handleKeydown"
        ></textarea>
        <button class="primary-button composer-submit" type="submit" :disabled="!canSubmit">
          <span v-if="messagesStore.isSending || upload.isUploading.value" class="button-spinner" aria-hidden="true"></span>
          <span>{{ upload.isUploading.value ? '上传中' : messagesStore.isSending ? '发送中' : '发送' }}</span>
        </button>
      </form>
      <div class="composer-hint">
        <span>Enter 发送，Shift + Enter 换行 · 可粘贴或拖入图片</span>
        <span class="footer-spacer"></span>
        <span :class="{ 'composer-count--limit': isNearLimit }">{{ draft.length }} / {{ MAX_MESSAGE_LENGTH }}</span>
      </div>
    </footer>
  </section>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { MAX_MESSAGE_LENGTH } from '@/api/message'
import { useFileUpload } from '@/composables/useFileUpload'
import { formatFullTime, formatSeparator, parseDateTime } from '@/utils/date'
import { useFriendsStore } from '@/stores/friends'
import { useMessagesStore } from '@/stores/messages'
import type { ChatMessage } from '@/stores/messages'

interface RenderEntry {
  key: string
  message?: ChatMessage
  date: Date | null
  separator?: string
}

const route = useRoute()
const messagesStore = useMessagesStore()
const friendsStore = useFriendsStore()
const upload = useFileUpload()

const scrollRef = ref<HTMLElement | null>(null)
const composerRef = ref<HTMLTextAreaElement | null>(null)
const draft = ref('')
const avatarFailed = ref(false)
const showJumpButton = ref(false)
let submitting = false

const peerId = computed(() => {
  const value = route.params.friendId
  const parsed = typeof value === 'string' ? Number(value) : Number.NaN
  return Number.isFinite(parsed) ? parsed : 0
})

const peerProfile = computed(() => messagesStore.activeProfile)
const isFriend = computed(() => messagesStore.isActivePeerFriend)
const emptyHint = computed(() => (isFriend.value
  ? '发出第一条消息，开始你们的对话。'
  : '添加好友后就可以开始聊天了。'))

const displayMessages = computed(() => messagesStore.activeMessages)
const isNearLimit = computed(() => draft.value.length > MAX_MESSAGE_LENGTH - 100)
const canSend = computed(() => isFriend.value && peerId.value > 0)
const canSubmit = computed(() => canSend.value && draft.value.trim().length > 0 && !upload.isUploading.value)

const composerPlaceholder = computed(() => (canSend.value ? '输入消息…' : '需要先成为好友才能发送消息'))

const renderList = computed<RenderEntry[]>(() => {
  const entries: RenderEntry[] = []
  let previousTime: number | null = null

  displayMessages.value.forEach((message, index) => {
    const date = parseDateTime(message.sendTime)
    const time = date?.getTime() ?? null
    const needsSeparator = previousTime === null || (time !== null && time - previousTime > 5 * 60 * 1000)

    if (needsSeparator) {
      entries.push({
        key: `sep-${message.localId}-${index}`,
        date,
        separator: formatSeparator(date)
      })
    }

    entries.push({ key: `${message.localId}-${index}`, message, date })
    if (time !== null) previousTime = time
  })

  return entries
})

/** 切换会话期间由 watch(peerId) 统一负责滚动，避免和其他监听互相打断。 */
let switchingPeer = false

function isReadByPeer(message: ChatMessage): boolean {
  return message.status === 2
}

function fileNameOf(url: string): string {
  const clean = url.split('?')[0]
  const segments = clean.split('/')
  return decodeURIComponent(segments[segments.length - 1] || '文件')
}

/** 选图片 → 上传到 `POST /image` → 以 contentType=2 发送，content 存图片地址（支持多选连发） */
async function sendImage(): Promise<void> {
  if (!canSend.value) return

  const results = await upload.pickAndUploadBatch('image')
  for (const result of results) {
    await messagesStore.sendMessage(result.url, 2, result.previewUrl)
  }
}

/** 选文件 → 上传到 `POST /file` → 以 contentType=3 发送，content 存文件地址 */
async function sendFile(): Promise<void> {
  if (!canSend.value) return

  const result = await upload.pickAndUpload('file')
  if (!result) return

  await messagesStore.sendMessage(result.url, 3)
}

/** 直接粘贴或拖入图片，省掉"先选文件再发送" */
async function handlePastedFile(file: File): Promise<void> {
  if (!canSend.value) return

  const result = await upload.uploadDropped(file)
  if (!result) return

  await messagesStore.sendMessage(result.url, result.kind === 'image' ? 2 : 3, result.previewUrl)
}

/** textarea 随内容高度自适应，最多 5 行左右。 */
function autoResize(): void {
  const element = composerRef.value
  if (!element) return

  element.style.height = 'auto'
  element.style.height = `${Math.min(element.scrollHeight, 132)}px`
}

function isNearBottom(): boolean {
  const element = scrollRef.value
  if (!element) return true
  return element.scrollHeight - element.scrollTop - element.clientHeight < 90
}

function scrollToBottom(smooth = false): void {
  const element = scrollRef.value
  if (!element) return

  element.scrollTo({ top: element.scrollHeight, behavior: smooth ? 'smooth' : 'auto' })
  showJumpButton.value = false
}

function handleScroll(): void {
  showJumpButton.value = !isNearBottom()
}

function handleKeydown(event: KeyboardEvent): void {
  if (event.key !== 'Enter' || event.shiftKey || event.isComposing) return
  event.preventDefault()
  void handleSubmit()
}

async function handleSubmit(): Promise<void> {
  const content = draft.value.trim()
  if (!content || !canSend.value || submitting) return

  // 连点 / Enter 与 submit 同时触发时只放第一次过去
  submitting = true
  draft.value = ''
  await nextTick()
  autoResize()
  scrollToBottom()

  try {
    await messagesStore.sendMessage(content)
  } finally {
    submitting = false
  }
}

/** Ctrl/Cmd + V 粘贴图片直接上传发送 */
function handlePaste(event: ClipboardEvent): void {
  if (!canSend.value) return

  const items = event.clipboardData?.items
  if (!items) return

  for (let index = 0; index < items.length; index += 1) {
    const item = items[index]
    if (item.kind !== 'file') continue

    const file = item.getAsFile()
    if (!file || !file.type.startsWith('image/')) continue

    event.preventDefault()
    void handlePastedFile(file)
    return
  }
}

/** 拖入文件到输入区直接上传发送 */
function handleDrop(event: DragEvent): void {
  const files = event.dataTransfer?.files
  if (!files || !files.length || !canSend.value) return

  event.preventDefault()
  void handlePastedFile(files[0])
}

watch(peerId, async (next, previous) => {
  if (next === previous) return

  switchingPeer = true
  avatarFailed.value = false
  draft.value = ''
  await messagesStore.openConversation(next)

  await nextTick()
  autoResize()
  scrollToBottom()
  switchingPeer = false
}, { immediate: true })

watch(() => displayMessages.value.length, async (length, previous) => {
  // 自己发消息、本来就在底部、或首次加载时，自动跟随到最新消息。
  const wasNearBottom = isNearBottom()
  const last = displayMessages.value[length - 1]
  const isMine = last ? last.senderId === messagesStore.currentUserId : false
  const isFirstLoad = previous === 0 && length > 0

  await nextTick()
  if (switchingPeer) return

  if (isMine || isFirstLoad || wasNearBottom) scrollToBottom()
  else showJumpButton.value = true
})

onMounted(() => {
  upload.mount()
  if (peerId.value > 0) void messagesStore.openConversation(peerId.value)
})

onBeforeUnmount(() => {
  upload.unmount()
  messagesStore.closeConversation()
})

// 好友列表后于会话加载完成时，资料会自动补上；这里只需要让模板重新渲染。
watch(() => friendsStore.friends.length, () => { avatarFailed.value = false })
</script>
