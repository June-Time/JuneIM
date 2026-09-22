<template>
  <div
    v-if="open"
    class="password-dialog"
    role="dialog"
    aria-modal="true"
    aria-labelledby="password-dialog-title"
    @click.self="requestClose"
  >
    <div class="password-dialog-card">
      <header class="password-dialog-head">
        <div>
          <p class="eyebrow">ACCOUNT SECURITY</p>
          <h2 id="password-dialog-title">修改密码</h2>
        </div>
        <button class="icon-button icon-button--quiet" type="button" aria-label="关闭" title="关闭" @click="requestClose">
          <span aria-hidden="true">✕</span>
        </button>
      </header>

      <form class="password-form" novalidate @submit.prevent="submit">
        <div class="form-field" :class="{ 'form-field--invalid': errors.oldPassword }">
          <label for="password-dialog-old">当前密码</label>
          <div class="password-control">
            <input
              id="password-dialog-old"
              ref="firstField"
              v-model="form.oldPassword"
              class="auth-input auth-input--password"
              :type="visibility.old ? 'text' : 'password'"
              autocomplete="current-password"
              minlength="6"
              maxlength="16"
              placeholder="请输入正在使用的密码"
              :aria-invalid="Boolean(errors.oldPassword)"
              aria-describedby="password-dialog-old-error"
              :disabled="isSubmitting"
              @input="clearFeedback"
              @blur="validateField('oldPassword')"
            />
            <button class="password-toggle" type="button" :aria-label="visibility.old ? '隐藏当前密码' : '显示当前密码'" :aria-pressed="visibility.old" :disabled="isSubmitting" @click="visibility.old = !visibility.old">{{ visibility.old ? '隐藏' : '显示' }}</button>
          </div>
          <p id="password-dialog-old-error" class="field-error" aria-live="polite">{{ errors.oldPassword }}</p>
        </div>

        <div class="form-field" :class="{ 'form-field--invalid': errors.newPassword }">
          <label for="password-dialog-new">新密码</label>
          <div class="password-control">
            <input
              id="password-dialog-new"
              v-model="form.newPassword"
              class="auth-input auth-input--password"
              :type="visibility.new ? 'text' : 'password'"
              autocomplete="new-password"
              minlength="6"
              maxlength="16"
              placeholder="6-16 位，建议字母加数字"
              :aria-invalid="Boolean(errors.newPassword)"
              aria-describedby="password-dialog-new-error"
              :disabled="isSubmitting"
              @input="clearFeedback"
              @blur="validateField('newPassword')"
            />
            <button class="password-toggle" type="button" :aria-label="visibility.new ? '隐藏新密码' : '显示新密码'" :aria-pressed="visibility.new" :disabled="isSubmitting" @click="visibility.new = !visibility.new">{{ visibility.new ? '隐藏' : '显示' }}</button>
          </div>
          <p id="password-dialog-new-error" class="field-error" aria-live="polite">{{ errors.newPassword }}</p>
        </div>

        <div class="form-field" :class="{ 'form-field--invalid': errors.confirmPassword }">
          <label for="password-dialog-confirm">确认新密码</label>
          <div class="password-control">
            <input
              id="password-dialog-confirm"
              v-model="form.confirmPassword"
              class="auth-input auth-input--password"
              :type="visibility.confirm ? 'text' : 'password'"
              autocomplete="new-password"
              minlength="6"
              maxlength="16"
              placeholder="再输入一次新密码"
              :aria-invalid="Boolean(errors.confirmPassword)"
              aria-describedby="password-dialog-confirm-error"
              :disabled="isSubmitting"
              @input="clearFeedback"
              @blur="validateField('confirmPassword')"
            />
            <button class="password-toggle" type="button" :aria-label="visibility.confirm ? '隐藏确认密码' : '显示确认密码'" :aria-pressed="visibility.confirm" :disabled="isSubmitting" @click="visibility.confirm = !visibility.confirm">{{ visibility.confirm ? '隐藏' : '显示' }}</button>
          </div>
          <p id="password-dialog-confirm-error" class="field-error" aria-live="polite">{{ errors.confirmPassword }}</p>
        </div>

        <div v-if="error" class="profile-feedback profile-feedback--error" role="alert">{{ error }}</div>
        <div v-if="success" class="profile-feedback profile-feedback--success" role="status">密码已更新，可以继续使用当前登录状态。</div>

        <footer class="password-dialog-foot">
          <button class="secondary-button" type="button" :disabled="isSubmitting" @click="requestClose">取消</button>
          <button class="primary-button" type="submit" :disabled="isSubmitting || success">
            <span v-if="isSubmitting" class="button-spinner" aria-hidden="true"></span>
            <span>{{ isSubmitting ? '正在更新' : '更新密码' }}</span>
          </button>
        </footer>
      </form>
    </div>
  </div>
</template>

<script setup lang="ts">
/* eslint-disable no-undef -- defineProps/defineEmits are Vue compiler macros; the rule does not know them in <script setup>. */
import { nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { ApiError } from '@/api/http'
import type { PasswordCredentials } from '@/types'
import { useAuthStore } from '@/stores/auth'

type PasswordField = keyof PasswordCredentials

const props = defineProps<{ open: boolean }>()
const emit = defineEmits<{ (event: 'close'): void }>()

const authStore = useAuthStore()
const firstField = ref<HTMLInputElement | null>(null)
const isSubmitting = ref(false)
const error = ref('')
const success = ref(false)

const form = reactive<PasswordCredentials>({ oldPassword: '', newPassword: '', confirmPassword: '' })
const errors = reactive<Record<PasswordField, string>>({ oldPassword: '', newPassword: '', confirmPassword: '' })
const visibility = reactive({ old: false, new: false, confirm: false })

function resetForm(): void {
  form.oldPassword = ''
  form.newPassword = ''
  form.confirmPassword = ''
  errors.oldPassword = ''
  errors.newPassword = ''
  errors.confirmPassword = ''
  visibility.old = false
  visibility.new = false
  visibility.confirm = false
  error.value = ''
  success.value = false
  isSubmitting.value = false
}

function validateField(field: PasswordField): boolean {
  const value = form[field]
  if (!value.trim()) errors[field] = '密码不能为空'
  else if (value.length < 6 || value.length > 16) errors[field] = '密码长度必须在6到16位之间'
  else if (field === 'confirmPassword' && value !== form.newPassword) errors[field] = '两次新密码不一致'
  else errors[field] = ''
  return !errors[field]
}

function validate(): boolean {
  return (Object.keys(errors) as PasswordField[]).every(validateField)
}

function clearFeedback(): void {
  error.value = ''
  success.value = false
}

function requestClose(): void {
  if (isSubmitting.value) return
  emit('close')
}

async function submit(): Promise<void> {
  clearFeedback()
  if (!validate()) return
  isSubmitting.value = true
  try {
    await authStore.updatePassword({ ...form })
    resetForm()
    success.value = true
  } catch (err) {
    error.value = err instanceof ApiError ? err.message : '密码更新失败，请稍后重试。'
  } finally {
    isSubmitting.value = false
  }
}

function handleKeydown(event: KeyboardEvent): void {
  // The listener lives for the component's lifetime and only reacts while visible.
  if (!props.open || event.key !== 'Escape') return
  event.stopPropagation()
  requestClose()
}

// 关闭时清空输入，打开时把焦点交给第一个输入框。
watch(
  () => props.open,
  async (open) => {
    if (open) {
      await nextTick()
      firstField.value?.focus()
    } else {
      resetForm()
    }
  }
)

onMounted(() => {
  document.addEventListener('keydown', handleKeydown)
})

onBeforeUnmount(() => {
  document.removeEventListener('keydown', handleKeydown)
})
</script>
