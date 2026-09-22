<template>
  <section class="profile-view" aria-labelledby="profile-title">
    <header class="profile-topbar">
      <div>
        <p class="eyebrow">YOUR IDENTITY</p>
        <h1 id="profile-title">个人资料</h1>
      </div>
      <RouterLink class="icon-button" to="/workspace" aria-label="返回工作台" title="返回工作台">
        <span aria-hidden="true">↗</span>
      </RouterLink>
    </header>

    <div v-if="isLoading" class="profile-state" role="status">
      <span class="button-spinner button-spinner--ink" aria-hidden="true"></span>
      <span>正在读取你的资料…</span>
    </div>

    <div v-else class="profile-content">
      <div v-if="loadError" class="profile-feedback profile-feedback--error" role="alert">
        {{ loadError }}
        <button class="text-button" type="button" @click="loadProfile">重新加载</button>
      </div>

      <form class="profile-card" novalidate @submit.prevent="saveProfile">
        <div class="profile-card-heading">
          <div>
            <p class="eyebrow">PUBLIC PROFILE</p>
            <h2>个人信息</h2>
          </div>
          <div class="profile-avatar-preview" aria-hidden="true">
            <img v-if="form.avatar && !avatarError" :src="form.avatar" alt="" @error="avatarError = true" />
            <span v-else>{{ avatarLabel }}</span>
          </div>
        </div>

        <div class="profile-readonly">
          <span>用户名</span>
          <strong>{{ authStore.username || '未设置' }}</strong>
        </div>

        <div class="profile-form-grid">
          <div class="form-field" :class="{ 'form-field--invalid': profileErrors.nickname }">
            <label for="profile-nickname">昵称</label>
            <input id="profile-nickname" v-model="form.nickname" class="auth-input" type="text" maxlength="10" autocomplete="nickname" :aria-invalid="Boolean(profileErrors.nickname)" aria-describedby="profile-nickname-error" :disabled="isSaving" @input="clearProfileFeedback" @blur="validateProfileField('nickname')" />
            <p id="profile-nickname-error" class="field-error" aria-live="polite">{{ profileErrors.nickname }}</p>
          </div>

          <div class="form-field" :class="{ 'form-field--invalid': profileErrors.gender }">
            <label for="profile-gender">性别</label>
            <select id="profile-gender" v-model="form.gender" class="auth-select" :aria-invalid="Boolean(profileErrors.gender)" aria-describedby="profile-gender-error" :disabled="isSaving" @change="clearProfileFeedback">
              <option value="">未设置</option>
              <option value="0">男</option>
              <option value="1">女</option>
            </select>
            <p id="profile-gender-error" class="field-error" aria-live="polite">{{ profileErrors.gender }}</p>
          </div>
        </div>

        <div class="form-field" :class="{ 'form-field--invalid': profileErrors.avatar }">
          <span class="field-label">头像 <span class="field-optional">可选</span></span>
          <div class="profile-avatar-actions">
            <div class="profile-avatar-current">
              <img v-if="form.avatar && !avatarError" :src="form.avatar" alt="当前头像" @error="avatarError = true" />
              <span v-else aria-hidden="true">{{ avatarLabel }}</span>
            </div>
            <div class="profile-avatar-controls">
              <button
                class="secondary-button secondary-button--compact"
                type="button"
                :disabled="isSaving || avatarUpload.isUploading.value"
                @click="pickAvatar"
              >
                <span v-if="avatarUpload.isUploading.value" class="button-spinner button-spinner--ink" aria-hidden="true"></span>
                {{ avatarUpload.isUploading.value ? '上传中' : (form.avatar ? '更换头像' : '上传头像') }}
              </button>
              <button
                v-if="form.avatar"
                class="ghost-danger-button"
                type="button"
                :disabled="isSaving"
                @click="clearAvatar"
              >移除</button>
              <p class="field-hint">从电脑里选一张图片即可，支持 PNG/JPG/GIF，不超过 10MB。</p>
            </div>
          </div>
          <p v-if="avatarUpload.uploadError.value" class="field-error" role="alert">{{ avatarUpload.uploadError.value }}</p>
          <p id="profile-avatar-error" class="field-error" aria-live="polite">{{ profileErrors.avatar }}</p>
        </div>

        <div class="form-field" :class="{ 'form-field--invalid': profileErrors.signature }">
          <label for="profile-signature">个性签名 <span class="field-optional">可选</span></label>
          <textarea id="profile-signature" v-model="form.signature" class="auth-textarea" maxlength="100" rows="3" placeholder="写一句介绍自己的话" :aria-invalid="Boolean(profileErrors.signature)" aria-describedby="profile-signature-error" :disabled="isSaving" @input="clearProfileFeedback" @blur="validateProfileField('signature')"></textarea>
          <p id="profile-signature-error" class="field-error" aria-live="polite">{{ profileErrors.signature }}</p>
        </div>

        <div v-if="profileError" class="profile-feedback profile-feedback--error" role="alert">{{ profileError }}</div>
        <div v-if="profileSuccess" class="profile-feedback profile-feedback--success" role="status">资料已保存</div>
        <button class="primary-button primary-button--full" type="submit" :disabled="isSaving">
          <span v-if="isSaving" class="button-spinner" aria-hidden="true"></span>
          <span>{{ isSaving ? '正在保存' : '保存资料' }}</span>
        </button>
      </form>

      <section class="profile-security-card" aria-labelledby="profile-security-title">
        <div class="profile-card-heading">
          <div>
            <p class="eyebrow">ACCOUNT SECURITY</p>
            <h2 id="profile-security-title">账号安全</h2>
          </div>
          <span class="profile-security-badge" aria-hidden="true">🔒</span>
        </div>
        <p class="profile-security-copy">
          定期更换密码可以降低账号被盗的风险。密码长度 6-16 位，修改成功后当前登录状态仍然有效。
        </p>
        <button class="secondary-button profile-security-button" type="button" @click="openPasswordDialog">修改密码</button>
      </section>
    </div>

    <PasswordDialog :open="isPasswordDialogOpen" @close="closePasswordDialog" />
  </section>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import PasswordDialog from '@/components/PasswordDialog.vue'
import { ApiError } from '@/api/http'
import { useFileUpload } from '@/composables/useFileUpload'
import type { UserProfile } from '@/types'
import { useAuthStore } from '@/stores/auth'

type ProfileField = keyof UserProfile

const authStore = useAuthStore()
const avatarUpload = useFileUpload()
const isLoading = ref(true)
const loadError = ref('')
const isSaving = ref(false)
const profileError = ref('')
const profileSuccess = ref(false)
const isPasswordDialogOpen = ref(false)
const avatarError = ref(false)

const form = reactive({ nickname: '', avatar: '', gender: '' as '' | '0' | '1', signature: '' })
const profileErrors = reactive<Record<ProfileField, string>>({ nickname: '', avatar: '', gender: '', signature: '' })

const avatarLabel = computed(() => (form.nickname || authStore.username || 'J').slice(0, 1).toUpperCase())

function setForm(profile: UserProfile): void {
  form.nickname = profile.nickname || ''
  form.avatar = profile.avatar || ''
  form.gender = profile.gender === 0 || profile.gender === 1 ? String(profile.gender) as '0' | '1' : ''
  form.signature = profile.signature || ''
  avatarError.value = false
}

async function loadProfile(): Promise<void> {
  isLoading.value = true
  loadError.value = ''
  try {
    setForm(await authStore.loadProfile())
  } catch (error) {
    loadError.value = error instanceof ApiError ? error.message : '无法加载个人资料，请稍后重试。'
  } finally {
    isLoading.value = false
  }
}

function validateProfileField(field: ProfileField): boolean {
  const value = form[field]
  if (field === 'nickname') profileErrors.nickname = value.length > 10 ? '昵称长度不能超过10位' : ''
  else if (field === 'avatar') profileErrors.avatar = value.length > 255 ? '头像地址长度不能超过255位' : ''
  else if (field === 'signature') profileErrors.signature = value.length > 100 ? '个性签名长度不能超过100位' : ''
  else profileErrors.gender = value === '' || value === '0' || value === '1' ? '' : '性别只能是男或女'
  return !profileErrors[field]
}

function validateProfile(): boolean {
  return (Object.keys(profileErrors) as ProfileField[]).every(validateProfileField)
}

function clearProfileFeedback(): void {
  profileError.value = ''
  profileSuccess.value = false
}

/**
 * 头像的「上传头像」按钮：走 `POST /image` 上传，成功后把返回的
 * `imagePath` 静默记进 `form.avatar`（界面上不再展示图片地址），
 * 用户再点「保存资料」即可写回个人资料。
 */
async function pickAvatar(): Promise<void> {
  clearProfileFeedback()
  avatarUpload.clearError()

  const result = await avatarUpload.pickAndUpload('image')
  if (!result) return

  form.avatar = result.url
  avatarError.value = false
  profileErrors.avatar = ''
  profileSuccess.value = false
}

function clearAvatar(): void {
  form.avatar = ''
  avatarError.value = false
  profileErrors.avatar = ''
  clearProfileFeedback()
}

async function saveProfile(): Promise<void> {
  clearProfileFeedback()
  if (!validateProfile()) return
  isSaving.value = true
  const profile: UserProfile = {
    nickname: form.nickname.trim(),
    avatar: form.avatar.trim(),
    gender: form.gender === '' ? null : Number(form.gender),
    signature: form.signature.trim()
  }
  try {
    await authStore.updateProfile(profile)
    setForm(profile)
    profileSuccess.value = true
  } catch (error) {
    profileError.value = error instanceof ApiError ? error.message : '资料保存失败，请稍后重试。'
  } finally {
    isSaving.value = false
  }
}

function openPasswordDialog(): void {
  isPasswordDialogOpen.value = true
}

function closePasswordDialog(): void {
  isPasswordDialogOpen.value = false
}

onMounted(() => {
  avatarUpload.mount()
  void loadProfile()
})

onBeforeUnmount(() => {
  avatarUpload.unmount()
})
</script>
