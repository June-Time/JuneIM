<template>
  <section class="friends-view" aria-labelledby="groups-title">
    <header class="friends-topbar">
      <div><p class="eyebrow">YOUR CIRCLES</p><h1 id="groups-title">群聊</h1></div>
      <div class="friends-topbar-actions">
        <button class="icon-button" type="button" aria-label="刷新群聊列表" title="刷新群聊列表" :disabled="groupsStore.isSyncing" @click="refreshList">
          <span aria-hidden="true" :class="{ 'group-spin': groupsStore.isSyncing }">↻</span>
        </button>
        <button class="primary-button primary-button--compact" type="button" @click="openCreateDialog">＋ 创建群聊</button>
      </div>
    </header>

    <div v-if="groupsStore.actionError" class="friends-feedback friends-feedback--error" role="alert">{{ groupsStore.actionError }}</div>
    <div v-if="groupsStore.successMessage" class="friends-feedback friends-feedback--success" role="status">{{ groupsStore.successMessage }}</div>
    <div v-if="groupsStore.errorMessage" class="friends-feedback friends-feedback--error" role="alert">
      {{ groupsStore.errorMessage }}
      <button class="text-button" type="button" @click="refreshList">重新加载</button>
    </div>

    <div v-if="groupsStore.isSyncing && !groupsStore.groups.length" class="friends-state" role="status">
      <span class="button-spinner button-spinner--ink" aria-hidden="true"></span>正在加载群聊…
    </div>

    <div v-else-if="!groupsStore.groups.length" class="friends-empty">
      <div class="empty-orbit" aria-hidden="true">#</div>
      <h2>还没有加入任何群聊</h2>
      <p>创建一个群聊，再把好友拉进来一起聊。</p>
      <button class="primary-button" type="button" @click="openCreateDialog">创建第一个群聊</button>
    </div>

    <div v-else class="friends-panel">
      <div class="group-list">
        <article v-for="group in sortedGroups" :key="group.id" class="friend-card group-card">
          <div class="friend-avatar group-avatar">
            <img v-if="group.avatar && !avatarFailed[`group-${group.id}`]" :src="group.avatar" alt="" @error="markAvatarFailed(`group-${group.id}`)" />
            <span v-else>{{ groupInitial(group) }}</span>
          </div>
          <div class="friend-copy">
            <strong>{{ group.groupName || `群聊 #${group.id}` }}<span v-if="unreadByGroup[group.id]" class="unread-badge unread-badge--inline">{{ unreadByGroup[group.id] > 99 ? '99+' : unreadByGroup[group.id] }}</span></strong>
            <span>ID {{ group.id }} · {{ group.memberCount }} 位成员 · {{ group.role === GROUP_ROLE_OWNER ? '我是群主' : '我是成员' }}</span>
            <small>{{ group.description || '这个群还没有简介' }}</small>
          </div>
          <div class="friend-card-actions">
            <RouterLink class="primary-button primary-button--compact" :to="{ name: 'group-chat', params: { groupId: String(group.id) } }">进入群聊</RouterLink>
            <button class="secondary-button secondary-button--compact" type="button" @click="openManageDialog(group)">管理</button>
          </div>
        </article>
      </div>
    </div>

    <!-- 创建群聊 -->
    <div v-if="dialog === 'create'" class="group-dialog" role="dialog" aria-modal="true" aria-labelledby="group-create-title" @click.self="closeDialog">
      <div class="group-dialog-card">
        <header class="group-dialog-head">
          <div><p class="eyebrow">NEW GROUP</p><h2 id="group-create-title">创建群聊</h2></div>
          <button class="icon-button icon-button--quiet" type="button" aria-label="关闭" title="关闭" @click="closeDialog"><span aria-hidden="true">✕</span></button>
        </header>

        <form class="group-form" @submit.prevent="submitCreate">
          <label class="group-field">
            <span>群名称</span>
            <input v-model="createForm.groupName" type="text" :maxlength="GROUP_NAME_MAX_LENGTH" :placeholder="`${GROUP_NAME_MIN_LENGTH}-${GROUP_NAME_MAX_LENGTH} 个字符`" />
            <small :class="{ 'group-field-hint--error': !isGroupNameValid }">群名长度必须在 {{ GROUP_NAME_MIN_LENGTH }} 到 {{ GROUP_NAME_MAX_LENGTH }} 位之间（后端也会校验）</small>
          </label>
          <div class="group-field">
            <span>群头像（可选）</span>
            <div class="upload-field">
              <input
                class="upload-field-input"
                type="text"
                :value="createForm.avatar"
                placeholder="还没有上传群头像"
                readonly
                tabindex="-1"
                aria-hidden="true"
              />
              <button
                class="secondary-button secondary-button--compact upload-field-button"
                type="button"
                :disabled="isSubmitting || avatarUpload.isUploading.value"
                @click="pickCreateAvatar"
              >
                <span v-if="avatarUpload.isUploading.value" class="button-spinner button-spinner--ink" aria-hidden="true"></span>
                {{ avatarUpload.isUploading.value ? '上传中' : '选择图片' }}
              </button>
              <button
                v-if="createForm.avatar"
                class="ghost-danger-button upload-field-clear"
                type="button"
                :disabled="isSubmitting"
                @click="createForm.avatar = ''"
              >清除</button>
            </div>
            <small v-if="avatarUpload.uploadError.value" class="group-field-hint--error" role="alert">{{ avatarUpload.uploadError.value }}</small>
          </div>
          <label class="group-field">
            <span>群简介（可选）</span>
            <textarea v-model="createForm.description" rows="2" :maxlength="GROUP_DESCRIPTION_MAX_LENGTH" placeholder="这个群是做什么的"></textarea>
            <small>{{ createForm.description.length }} / {{ GROUP_DESCRIPTION_MAX_LENGTH }}</small>
          </label>

          <footer class="group-dialog-foot">
            <button class="secondary-button" type="button" @click="closeDialog">取消</button>
            <button class="primary-button" type="submit" :disabled="!canCreate || isSubmitting">
              <span v-if="isSubmitting" class="button-spinner" aria-hidden="true"></span>
              {{ isSubmitting ? '创建中' : '创建群聊' }}
            </button>
          </footer>
        </form>
      </div>
    </div>

    <!-- 群管理 -->
    <div v-if="dialog === 'manage' && managedGroup" class="group-dialog" role="dialog" aria-modal="true" aria-labelledby="group-manage-title" @click.self="closeDialog">
      <div class="group-dialog-card group-dialog-card--wide">
        <header class="group-dialog-head">
          <div><p class="eyebrow">GROUP SETTINGS</p><h2 id="group-manage-title">{{ managedGroup.groupName || `群聊 #${managedGroup.id}` }}</h2></div>
          <button class="icon-button icon-button--quiet" type="button" aria-label="关闭" title="关闭" @click="closeDialog"><span aria-hidden="true">✕</span></button>
        </header>

        <div class="group-dialog-body">
          <p class="group-dialog-meta">
            ID {{ managedGroup.id }} · {{ managedGroup.memberCount }} 位成员 ·
            {{ managedGroup.role === GROUP_ROLE_OWNER ? '你是群主' : '你是普通成员' }}
          </p>

          <form v-if="isManagedOwner" class="group-form" @submit.prevent="submitUpdate">
            <p class="group-section-title">群资料</p>
            <label class="group-field">
              <span>群名称</span>
              <input v-model="editForm.groupName" type="text" :maxlength="GROUP_NAME_MAX_LENGTH" />
              <small :class="{ 'group-field-hint--error': !isEditNameValid }">群名长度必须在 {{ GROUP_NAME_MIN_LENGTH }} 到 {{ GROUP_NAME_MAX_LENGTH }} 位之间</small>
            </label>
            <div class="group-field">
              <span>群头像</span>
              <div class="upload-field">
                <input
                  class="upload-field-input"
                  type="text"
                  :value="editForm.avatar"
                  placeholder="还没有上传群头像"
                  readonly
                  tabindex="-1"
                  aria-hidden="true"
                />
                <button
                  class="secondary-button secondary-button--compact upload-field-button"
                  type="button"
                  :disabled="isSubmitting || avatarUpload.isUploading.value"
                  @click="pickEditAvatar"
                >
                  <span v-if="avatarUpload.isUploading.value" class="button-spinner button-spinner--ink" aria-hidden="true"></span>
                  {{ avatarUpload.isUploading.value ? '上传中' : '选择图片' }}
                </button>
                <button
                  v-if="editForm.avatar"
                  class="ghost-danger-button upload-field-clear"
                  type="button"
                  :disabled="isSubmitting"
                  @click="editForm.avatar = ''"
                >清除</button>
              </div>
              <small v-if="avatarUpload.uploadError.value" class="group-field-hint--error" role="alert">{{ avatarUpload.uploadError.value }}</small>
            </div>
            <label class="group-field">
              <span>群简介</span>
              <textarea v-model="editForm.description" rows="2" :maxlength="GROUP_DESCRIPTION_MAX_LENGTH"></textarea>
              <small>{{ editForm.description.length }} / {{ GROUP_DESCRIPTION_MAX_LENGTH }}</small>
            </label>
            <button class="primary-button primary-button--compact" type="submit" :disabled="!isEditNameValid || isSubmitting">
              {{ isSubmitting ? '保存中' : '保存群资料' }}
            </button>
          </form>

          <div class="group-section">
            <p class="group-section-title">群成员 <span class="group-count">{{ members.length }}</span></p>
            <div v-if="groupsStore.isLoadingMembers && !members.length" class="group-members-state">
              <span class="button-spinner button-spinner--ink" aria-hidden="true"></span>正在加载成员…
            </div>
            <ul v-else class="group-member-list">
              <li v-for="member in members" :key="member.id" class="group-member">
                <div class="friend-avatar group-member-avatar">
                  <img v-if="profileOf(member.userId)?.avatar && !avatarFailed[`member-${member.userId}`]" :src="profileOf(member.userId)?.avatar" alt="" @error="markAvatarFailed(`member-${member.userId}`)" />
                  <span v-else>{{ memberInitial(member) }}</span>
                </div>
                <div class="friend-copy">
                  <strong>
                    {{ groupsStore.memberName(member.userId) }}
                    <span v-if="member.role === GROUP_ROLE_OWNER" class="group-role-tag">群主</span>
                  </strong>
                  <span>ID {{ member.userId }}{{ member.groupNickname ? ` · 群昵称 ${member.groupNickname}` : '' }}</span>
                </div>
                <button
                  v-if="isManagedOwner && member.userId !== groupsStore.currentUserId"
                  class="ghost-danger-button"
                  type="button"
                  :disabled="busyMemberId === member.userId"
                  @click="kickMember(member.userId)"
                >{{ busyMemberId === member.userId ? '移出中' : '移出' }}</button>
              </li>
            </ul>
          </div>

          <div v-if="isManagedOwner" class="group-section">
            <p class="group-section-title">从好友里添加成员</p>
            <p class="group-dialog-hint">后端只允许群主添加成员，且成员必须在 `im_user` 里存在。</p>
            <div class="group-add-row">
              <select v-model.number="selectedFriendId">
                <option :value="0">选择好友…</option>
                <option v-for="friend in addableFriends" :key="friend.friendId" :value="friend.friendId">
                  {{ friendLabel(friend.friendId) }}（ID {{ friend.friendId }}）
                </option>
              </select>
              <button class="primary-button primary-button--compact" type="button" :disabled="!selectedFriendId || isAddingMember" @click="addMember">
                {{ isAddingMember ? '添加中' : '添加成员' }}
              </button>
            </div>
            <p v-if="!addableFriends.length" class="group-dialog-hint">好友都在群里了，先去联系人加几个好友。</p>
          </div>

          <footer class="group-dialog-foot">
            <button
              v-if="!isManagedOwner"
              class="ghost-danger-button"
              type="button"
              :disabled="isSubmitting"
              @click="quitGroup"
            >退出群聊</button>
            <button
              v-else
              class="ghost-danger-button"
              type="button"
              :disabled="isSubmitting"
              @click="disbandGroup"
            >解散群聊</button>
            <span class="footer-spacer"></span>
            <button class="secondary-button" type="button" @click="closeDialog">关闭</button>
          </footer>
        </div>
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  GROUP_DESCRIPTION_MAX_LENGTH,
  GROUP_NAME_MAX_LENGTH,
  GROUP_NAME_MIN_LENGTH,
  GROUP_ROLE_OWNER
} from '@/api/group'
import { ApiError } from '@/api/http'
import { useFileUpload } from '@/composables/useFileUpload'
import { useFriendsStore } from '@/stores/friends'
import { useGroupsStore } from '@/stores/groups'
import type { GroupSummary } from '@/stores/groups'
import type { GroupMemberVo } from '@/types'

type Dialog = 'none' | 'create' | 'manage'

const router = useRouter()
const groupsStore = useGroupsStore()
const friendsStore = useFriendsStore()
const avatarUpload = useFileUpload()

const avatarFailed = reactive<Record<string, boolean>>({})
const dialog = ref<Dialog>('none')
const managedGroupId = ref<number | null>(null)
const isSubmitting = ref(false)
const isAddingMember = ref(false)
const busyMemberId = ref<number | null>(null)
const selectedFriendId = ref(0)

const createForm = reactive({ groupName: '', avatar: '', description: '' })
const editForm = reactive({ groupName: '', avatar: '', description: '' })

const managedGroup = computed<GroupSummary | null>(() => (
  managedGroupId.value === null ? null : groupsStore.findGroup(managedGroupId.value) || null
))

const sortedGroups = computed(() => [...groupsStore.groups].sort((a, b) => b.id - a.id))

/** 每个群的未读消息数，取自群会话列表。 */
const unreadByGroup = computed<Record<number, number>>(() => {
  const result: Record<number, number> = {}
  groupsStore.conversations.forEach(item => { result[item.groupId] = item.unreadCount })
  return result
})
const isManagedOwner = computed(() => groupsStore.isOwner(managedGroupId.value ?? -1))
const members = computed<GroupMemberVo[]>(() => (
  managedGroupId.value === null ? [] : groupsStore.membersByGroup[String(managedGroupId.value)] || []
))

const isGroupNameValid = computed(() => {
  const length = createForm.groupName.trim().length
  return length >= GROUP_NAME_MIN_LENGTH && length <= GROUP_NAME_MAX_LENGTH
})
const isEditNameValid = computed(() => {
  const length = editForm.groupName.trim().length
  return length >= GROUP_NAME_MIN_LENGTH && length <= GROUP_NAME_MAX_LENGTH
})
const canCreate = computed(() => isGroupNameValid.value)

/** 已加入群的好友不能再重复添加，否则会撞 `uk_group_user` 唯一索引。 */
const addableFriends = computed(() => {
  const inGroup = new Set(members.value.map(member => member.userId))
  return friendsStore.friends.filter(friend => !inGroup.has(friend.friendId))
})

function markAvatarFailed(key: string): void {
  avatarFailed[key] = true
}

function groupInitial(group: GroupSummary): string {
  return (group.groupName || `群${group.id}`).slice(0, 1).toUpperCase()
}

function memberInitial(member: GroupMemberVo): string {
  return groupsStore.memberName(member.userId).slice(0, 1).toUpperCase()
}

function friendLabel(friendId: number): string {
  const profile = friendsStore.friends.find(item => item.friendId === friendId)?.profile
  return profile?.nickname || profile?.username || `用户 #${friendId}`
}

function openCreateDialog(): void {
  groupsStore.actionError = ''
  groupsStore.successMessage = ''
  createForm.groupName = ''
  createForm.avatar = ''
  createForm.description = ''
  dialog.value = 'create'
}

async function refreshList(): Promise<void> {
  groupsStore.errorMessage = ''
  try {
    await groupsStore.syncGroupList()
  } catch {
    // store 已经写好 errorMessage
  }
}

function openManageDialog(group: GroupSummary): void {
  groupsStore.actionError = ''
  groupsStore.successMessage = ''
  managedGroupId.value = group.id
  editForm.groupName = group.groupName
  editForm.avatar = group.avatar || ''
  editForm.description = group.description || ''
  selectedFriendId.value = 0
  dialog.value = 'manage'

  void groupsStore.openGroup(group.id)
  if (!friendsStore.friends.length) void friendsStore.loadFriends(true)
}

function closeDialog(): void {
  dialog.value = 'none'
  managedGroupId.value = null
}

/** 创建群聊时选群头像：走 `POST /image` 上传，把返回地址填进表单 */
async function pickCreateAvatar(): Promise<void> {
  avatarUpload.clearError()

  const result = await avatarUpload.pickAndUpload('image')
  if (!result) return

  createForm.avatar = result.url
}

/** 修改群资料时换群头像 */
async function pickEditAvatar(): Promise<void> {
  avatarUpload.clearError()

  const result = await avatarUpload.pickAndUpload('image')
  if (!result) return

  editForm.avatar = result.url
}

async function submitCreate(): Promise<void> {
  if (!canCreate.value || isSubmitting.value) return

  isSubmitting.value = true
  try {
    const created = await groupsStore.submitCreateGroup({
      groupName: createForm.groupName.trim(),
      avatar: createForm.avatar.trim() || undefined,
      description: createForm.description.trim() || undefined
    })
    closeDialog()
    if (created) await router.push({ name: 'group-chat', params: { groupId: String(created.id) } })
  } catch {
    // store 已经写好 actionError
  } finally {
    isSubmitting.value = false
  }
}

async function submitUpdate(): Promise<void> {
  const group = managedGroup.value
  if (!group || !isEditNameValid.value || isSubmitting.value) return

  isSubmitting.value = true
  try {
    await groupsStore.submitUpdateGroup({
      id: group.id,
      groupName: editForm.groupName.trim(),
      avatar: editForm.avatar.trim() || undefined,
      description: editForm.description.trim() || undefined
    })
    closeDialog()
  } catch {
    // store 已经写好 actionError
  } finally {
    isSubmitting.value = false
  }
}

async function addMember(): Promise<void> {
  const group = managedGroup.value
  if (!group || !selectedFriendId.value || isAddingMember.value) return

  isAddingMember.value = true
  try {
    await groupsStore.submitAddMember(group.id, selectedFriendId.value)
    selectedFriendId.value = 0
  } catch {
    // store 已经写好 actionError
  } finally {
    isAddingMember.value = false
  }
}

async function kickMember(userId: number): Promise<void> {
  const group = managedGroup.value
  if (!group || busyMemberId.value !== null) return
  if (!window.confirm(`确定要把 ${groupsStore.memberName(userId)} 移出群聊吗？`)) return

  busyMemberId.value = userId
  try {
    await groupsStore.submitKickMember(group.id, userId)
  } catch {
    // store 已经写好 actionError
  } finally {
    busyMemberId.value = null
  }
}

async function quitGroup(): Promise<void> {
  const group = managedGroup.value
  if (!group || isSubmitting.value) return
  if (!window.confirm(`确定要退出「${group.groupName || `群聊 #${group.id}`}」吗？`)) return

  isSubmitting.value = true
  try {
    await groupsStore.submitQuitGroup(group.id)
    closeDialog()
  } catch {
    // store 已经写好 actionError
  } finally {
    isSubmitting.value = false
  }
}

async function disbandGroup(): Promise<void> {
  const group = managedGroup.value
  if (!group || isSubmitting.value) return
  if (!window.confirm(`解散后群成员关系会被清空，且不可恢复。确定解散「${group.groupName || `群聊 #${group.id}`}」吗？`)) return

  isSubmitting.value = true
  try {
    await groupsStore.submitDeleteGroup(group.id)
    closeDialog()
  } catch (error) {
    groupsStore.actionError = error instanceof ApiError ? error.message : '解散群聊失败，请稍后重试。'
  } finally {
    isSubmitting.value = false
  }
}

onMounted(() => {
  avatarUpload.mount()
  void refreshList()
  if (!friendsStore.friends.length) void friendsStore.loadFriends(true)
})

onBeforeUnmount(() => {
  avatarUpload.unmount()
})
</script>
