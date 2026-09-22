<template>
  <section class="chat-view" aria-labelledby="group-chat-name">
    <header class="chat-topbar">
      <button class="icon-button chat-back" type="button" aria-label="返回会话列表" title="返回会话列表" @click="goBack">
        <span aria-hidden="true">←</span>
      </button>
      <div class="friend-avatar chat-peer-avatar group-avatar">
        <img v-if="group?.avatar && !avatarFailed" :src="group.avatar" alt="" @error="avatarFailed = true" />
        <span v-else>{{ groupInitial }}</span>
      </div>
      <div class="chat-peer-copy">
        <h2 id="group-chat-name">{{ groupTitle }}</h2>
        <p>
          <span>{{ group?.memberCount || members.length || 0 }} 位成员</span>
          <span class="chat-peer-dot" aria-hidden="true">·</span>
          <span>ID {{ groupId }}</span>
          <span v-if="isOwner" class="chat-peer-dot" aria-hidden="true">·</span>
          <span v-if="isOwner">我是群主</span>
        </p>
      </div>
      <span class="chat-connection" :class="{ 'chat-connection--offline': !groupMessagesStore.isSocketOnline }">
        <span class="status-dot" :class="{ 'status-dot--warning': !groupMessagesStore.isSocketOnline }" aria-hidden="true"></span>
        {{ groupMessagesStore.isSocketOnline ? '实时在线' : '离线接收' }}
      </span>
      <button class="icon-button" type="button" aria-label="群成员" title="群成员" @click="toggleMembers">
        <span aria-hidden="true">♧</span>
      </button>
      <RouterLink class="icon-button" :to="{ name: 'groups' }" aria-label="管理群聊" title="管理群聊">
        <span aria-hidden="true">⚙</span>
      </RouterLink>
    </header>

    <div v-if="!isMember" class="chat-notice" role="status">
      你还没有加入这个群聊，可以先在<RouterLink :to="{ name: 'groups' }">群聊管理</RouterLink>里确认。
    </div>
    <div v-if="groupMessagesStore.errorMessage" class="chat-notice chat-notice--error" role="alert">
      {{ groupMessagesStore.errorMessage }}
    </div>

    <div class="chat-body">
      <div ref="scrollRef" class="chat-scroll" @scroll="handleScroll">
        <div v-if="groupMessagesStore.isSyncing && !displayMessages.length" class="chat-state" role="status">
          <span class="button-spinner button-spinner--ink" aria-hidden="true"></span>
          <span>正在同步群聊记录…</span>
        </div>

        <div v-else-if="!displayMessages.length" class="chat-empty">
          <div class="empty-orbit" aria-hidden="true"><span>#</span></div>
          <h3>还没有群聊记录</h3>
          <p>{{ isMember ? '发出第一条消息，让大家看到你。' : '加入群聊后就可以发言了。' }}</p>
        </div>

        <ol v-else class="message-list">
          <li v-for="entry in renderList" :key="entry.key" class="message-entry">
            <div v-if="entry.separator" class="message-separator"><span>{{ entry.separator }}</span></div>
            <article
              v-if="entry.message"
              class="message-row"
              :class="entry.message.senderId === groupMessagesStore.currentUserId ? 'message-row--mine' : 'message-row--theirs'"
            >
              <div v-if="entry.message.senderId !== groupMessagesStore.currentUserId" class="friend-avatar message-avatar">
                <img
                  v-if="senderProfile(entry.message.senderId)?.avatar && !avatarFailedByUser[entry.message.senderId]"
                  :src="senderProfile(entry.message.senderId)?.avatar"
                  alt=""
                  @error="markUserAvatarFailed(entry.message.senderId)"
                />
                <span v-else>{{ senderInitial(entry.message.senderId) }}</span>
              </div>
              <div class="message-body">
                <div class="message-meta">
                  <span class="message-owner">{{ entry.message.senderId === groupMessagesStore.currentUserId ? '我' : senderName(entry.message.senderId) }}</span>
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
                    <button class="text-button text-button--danger" type="button" @click="groupMessagesStore.retryMessage(entry.message.localId)">重试</button>
                  </template>
                </div>
              </div>
            </article>
          </li>
        </ol>

        <button v-if="showJumpButton" class="chat-jump-button" type="button" @click="scrollToBottom(true)">↓ 回到最新消息</button>
      </div>

      <aside v-if="isMembersOpen" class="group-member-panel" aria-label="群成员">
        <header class="group-member-panel-head">
          <strong>群成员 {{ members.length }}</strong>
          <button class="icon-button icon-button--quiet" type="button" aria-label="收起成员列表" title="收起" @click="isMembersOpen = false"><span aria-hidden="true">✕</span></button>
        </header>
        <div v-if="groupsStore.isLoadingMembers && !members.length" class="group-members-state">
          <span class="button-spinner button-spinner--ink" aria-hidden="true"></span>加载中…
        </div>
        <ul v-else class="group-member-list">
          <li v-for="member in members" :key="member.id" class="group-member">
            <div class="friend-avatar group-member-avatar">
              <img
                v-if="groupsStore.profileOf(member.userId)?.avatar && !avatarFailedByUser[member.userId]"
                :src="groupsStore.profileOf(member.userId)?.avatar"
                alt=""
                @error="markUserAvatarFailed(member.userId)"
              />
              <span v-else>{{ senderInitial(member.userId) }}</span>
            </div>
            <div class="friend-copy">
              <strong>{{ senderName(member.userId) }}<span v-if="member.role === GROUP_ROLE_OWNER" class="group-role-tag">群主</span></strong>
              <span>ID {{ member.userId }}</span>
            </div>
          </li>
        </ul>
      </aside>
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
            aria-label="发送图片"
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
          :maxlength="MAX_GROUP_MESSAGE_LENGTH"
          :placeholder="upload.isUploading.value ? `正在上传 ${upload.uploadingName.value}…` : composerPlaceholder"
          :disabled="!canSend || upload.isUploading.value"
          :aria-label="`在 ${groupTitle} 发言`"
          @input="autoResize"
          @keydown="handleKeydown"
        ></textarea>
        <button class="primary-button composer-submit" type="submit" :disabled="!canSubmit">
          <span v-if="groupMessagesStore.isSending || upload.isUploading.value" class="button-spinner" aria-hidden="true"></span>
          <span>{{ upload.isUploading.value ? '上传中' : groupMessagesStore.isSending ? '发送中' : '发送' }}</span>
        </button>
      </form>
      <div class="composer-hint">
        <span>Enter 发送，Shift + Enter 换行 · 可粘贴或拖入图片</span>
        <span class="footer-spacer"></span>
        <span :class="{ 'composer-count--limit': isNearLimit }">{{ draft.length }} / {{ MAX_GROUP_MESSAGE_LENGTH }}</span>
      </div>
    </footer>
  </section>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { GROUP_ROLE_OWNER, MAX_GROUP_MESSAGE_LENGTH } from '@/api/group'
import { useFileUpload } from '@/composables/useFileUpload'
import { formatFullTime, formatSeparator, parseDateTime } from '@/utils/date'
import { useGroupMessagesStore } from '@/stores/groupMessages'
import type { GroupChatMessage } from '@/stores/groupMessages'
import { useGroupsStore } from '@/stores/groups'

interface RenderEntry {
  key: string
  message?: GroupChatMessage
  date: Date | null
  separator?: string
}

const route = useRoute()
const router = useRouter()
const groupsStore = useGroupsStore()
const groupMessagesStore = useGroupMessagesStore()

const scrollRef = ref<HTMLElement | null>(null)
const composerRef = ref<HTMLTextAreaElement | null>(null)
const draft = ref('')
const avatarFailed = ref(false)
const showJumpButton = ref(false)
const isMembersOpen = ref(false)
/**
 * 同一次提交只允许发一次。
 * 连点发送按钮、或 Enter 和表单 submit 同时触发时，
 * 没有这道闸就会出现"一次输入 → 两条消息"。
 */
const isSubmitting = ref(false)
const avatarFailedByUser = reactive<Record<number, boolean>>({})
const upload = useFileUpload()

const groupId = computed(() => {
  const value = route.params.groupId
  const parsed = typeof value === 'string' ? Number(value) : Number.NaN
  return Number.isFinite(parsed) ? parsed : 0
})

const group = computed(() => groupsStore.findGroup(groupId.value) || null)
const groupTitle = computed(() => group.value?.groupName || `群聊 #${groupId.value}`)
const groupInitial = computed(() => groupTitle.value.slice(0, 1).toUpperCase())
const isOwner = computed(() => groupsStore.isOwner(groupId.value))
const isMember = computed(() => groupsStore.isMember(groupId.value))
const members = computed(() => groupsStore.membersByGroup[String(groupId.value)] || [])

const displayMessages = computed(() => groupMessagesStore.activeMessages)
const isNearLimit = computed(() => draft.value.length > MAX_GROUP_MESSAGE_LENGTH - 100)
const canSend = computed(() => isMember.value && groupId.value > 0)
const canSubmit = computed(() => canSend.value && draft.value.trim().length > 0 && !isSubmitting.value && !upload.isUploading.value)
const composerPlaceholder = computed(() => (canSend.value ? '说点什么…' : '加入群聊后才能发言'))

const renderList = computed<RenderEntry[]>(() => {
  const entries: RenderEntry[] = []
  let previousTime: number | null = null

  displayMessages.value.forEach((message, index) => {
    const date = parseDateTime(message.sendTime)
    const time = date?.getTime() ?? null
    const needsSeparator = previousTime === null || (time !== null && time - previousTime > 5 * 60 * 1000)

    if (needsSeparator) {
      entries.push({ key: `sep-${message.localId}-${index}`, date, separator: formatSeparator(date) })
    }

    entries.push({ key: `${message.localId}-${index}`, message, date })
    if (time !== null) previousTime = time
  })

  return entries
})

/** 切换群期间由 watch(groupId) 统一负责滚动，避免和其他监听互相打断。 */
let switchingGroup = false

function markUserAvatarFailed(userId: number): void {
  avatarFailedByUser[userId] = true
}

function senderProfile(userId: number) {
  if (userId === groupMessagesStore.currentUserId) return undefined
  return groupsStore.profileOf(userId)
}

function senderName(userId: number): string {
  if (userId === groupMessagesStore.currentUserId) return '我'
  return groupsStore.memberName(userId)
}

function senderInitial(userId: number): string {
  return senderName(userId).slice(0, 1).toUpperCase()
}

function fileNameOf(url: string): string {
  const clean = url.split('?')[0]
  const segments = clean.split('/')
  return decodeURIComponent(segments[segments.length - 1] || '文件')
}

/** 选图片 → 上传到 `POST /image` → 以 contentType=2 发到群里（支持多选连发） */
async function sendImage(): Promise<void> {
  if (!canSend.value) return

  const results = await upload.pickAndUploadBatch('image')
  for (const result of results) {
    await groupMessagesStore.sendMessage(result.url, 2, result.previewUrl)
  }
}

/** 选文件 → 上传到 `POST /file` → 以 contentType=3 发到群里 */
async function sendFile(): Promise<void> {
  if (!canSend.value) return

  const result = await upload.pickAndUpload('file')
  if (!result) return

  await groupMessagesStore.sendMessage(result.url, 3)
}

/** 粘贴 / 拖入的文件直接上传发送 */
async function handlePastedFile(file: File): Promise<void> {
  if (!canSend.value) return

  const result = await upload.uploadDropped(file)
  if (!result) return

  await groupMessagesStore.sendMessage(result.url, result.kind === 'image' ? 2 : 3, result.previewUrl)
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

function goBack(): void {
  void router.push({ name: 'workspace' })
}

function toggleMembers(): void {
  isMembersOpen.value = !isMembersOpen.value
  if (isMembersOpen.value) void groupsStore.loadMembers(groupId.value)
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
  if (!content || !canSend.value || isSubmitting.value) return

  // 先落闸再清空草稿，重复触发（连点 / Enter + submit 同时到达）会被直接挡掉。
  isSubmitting.value = true
  draft.value = ''
  await nextTick()
  autoResize()
  scrollToBottom()

  try {
    await groupMessagesStore.sendMessage(content)
  } finally {
    isSubmitting.value = false
  }
}

watch(groupId, async (next, previous) => {
  if (next === previous) return

  switchingGroup = true
  avatarFailed.value = false
  draft.value = ''
  isMembersOpen.value = false
  await groupMessagesStore.openGroupConversation(next)

  await nextTick()
  autoResize()
  scrollToBottom()
  switchingGroup = false
}, { immediate: true })

watch(() => displayMessages.value.length, async (length, previous) => {
  const wasNearBottom = isNearBottom()
  const last = displayMessages.value[length - 1]
  const isMine = last ? last.senderId === groupMessagesStore.currentUserId : false
  const isFirstLoad = previous === 0 && length > 0

  await nextTick()
  if (switchingGroup) return

  if (isMine || isFirstLoad || wasNearBottom) scrollToBottom()
  else showJumpButton.value = true
})

onMounted(() => {
  upload.mount()
  if (groupId.value > 0) void groupMessagesStore.openGroupConversation(groupId.value)
})

onBeforeUnmount(() => {
  upload.unmount()
  groupMessagesStore.closeGroupConversation()
})
</script>
