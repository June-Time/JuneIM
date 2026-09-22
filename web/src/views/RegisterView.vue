<template>
  <main class="auth-page">
    <section class="auth-card" aria-labelledby="register-title">
      <div class="auth-brand"><span>J</span> JuneIM</div>
      <p class="eyebrow">CREATE YOUR SPACE</p>
      <h1 id="register-title">创建你的消息空间</h1>
      <p class="auth-description">注册一个 JuneIM 账号，和朋友保持轻盈的连接。</p>

      <form class="auth-form" novalidate @submit.prevent="submit">
        <div class="form-field" :class="{ 'form-field--invalid': fieldErrors.username }">
          <label for="register-username">用户名</label>
          <input id="register-username" v-model="credentials.username" class="auth-input" name="username" type="text" autocomplete="username" minlength="4" maxlength="20" :aria-invalid="Boolean(fieldErrors.username)" aria-describedby="register-username-error" :disabled="isSubmitting" @blur="validateField('username')" @input="handleInput('username')" />
          <p id="register-username-error" class="field-error" aria-live="polite">{{ fieldErrors.username }}</p>
        </div>

        <div class="form-field" :class="{ 'form-field--invalid': fieldErrors.password }">
          <label for="register-password">密码</label>
          <div class="password-control">
            <input id="register-password" v-model="credentials.password" class="auth-input auth-input--password" name="password" :type="isPasswordVisible ? 'text' : 'password'" autocomplete="new-password" minlength="6" maxlength="16" :aria-invalid="Boolean(fieldErrors.password)" aria-describedby="register-password-error" :disabled="isSubmitting" @blur="validateField('password')" @input="handleInput('password')" />
            <button class="password-toggle" type="button" :aria-label="isPasswordVisible ? '隐藏密码' : '显示密码'" :aria-pressed="isPasswordVisible" :disabled="isSubmitting" @click="isPasswordVisible = !isPasswordVisible">{{ isPasswordVisible ? '隐藏' : '显示' }}</button>
          </div>
          <p id="register-password-error" class="field-error" aria-live="polite">{{ fieldErrors.password }}</p>
        </div>

        <div class="form-field" :class="{ 'form-field--invalid': fieldErrors.confirmPassword }">
          <label for="register-confirm-password">确认密码</label>
          <div class="password-control">
            <input id="register-confirm-password" v-model="credentials.confirmPassword" class="auth-input auth-input--password" name="confirmPassword" :type="isConfirmPasswordVisible ? 'text' : 'password'" autocomplete="new-password" minlength="6" maxlength="16" :aria-invalid="Boolean(fieldErrors.confirmPassword)" aria-describedby="register-confirm-password-error" :disabled="isSubmitting" @blur="validateField('confirmPassword')" @input="handleInput('confirmPassword')" />
            <button class="password-toggle" type="button" :aria-label="isConfirmPasswordVisible ? '隐藏确认密码' : '显示确认密码'" :aria-pressed="isConfirmPasswordVisible" :disabled="isSubmitting" @click="isConfirmPasswordVisible = !isConfirmPasswordVisible">{{ isConfirmPasswordVisible ? '隐藏' : '显示' }}</button>
          </div>
          <p id="register-confirm-password-error" class="field-error" aria-live="polite">{{ fieldErrors.confirmPassword }}</p>
        </div>

        <p v-if="requestError" class="auth-request-error" role="alert">{{ requestError }}</p>
        <button class="primary-button primary-button--full auth-submit" type="submit" :disabled="isSubmitting">
          <span v-if="isSubmitting" class="button-spinner" aria-hidden="true"></span>
          <span>{{ isSubmitting ? '正在创建' : '创建账号' }}</span>
          <span v-if="!isSubmitting" aria-hidden="true">↗</span>
        </button>
      </form>

      <p class="auth-switch">已经有账号？ <RouterLink :to="loginRoute">返回登录</RouterLink></p>
      <div class="auth-note"><span class="status-dot"></span>登录后可以完善个人资料</div>
    </section>
  </main>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError } from '@/api/http'
import type { LoginCredentials } from '@/api/auth'
import { useAuthStore } from '@/stores/auth'

interface RegisterForm extends LoginCredentials { confirmPassword: string }
type RegisterField = keyof RegisterForm

const router = useRouter()
const route = useRoute()
const authStore = useAuthStore()
const credentials = reactive<RegisterForm>({ username: '', password: '', confirmPassword: '' })
const fieldErrors = reactive<Record<RegisterField, string>>({ username: '', password: '', confirmPassword: '' })
const isPasswordVisible = ref(false)
const isConfirmPasswordVisible = ref(false)
const isSubmitting = ref(false)
const requestError = ref('')

const safeRedirect = computed(() => {
  const redirect = route.query.redirect
  if (typeof redirect !== 'string') return undefined
  if (!redirect.startsWith('/') || redirect.startsWith('//') || redirect.includes('\\')) return undefined
  return redirect
})
const loginRoute = computed(() => safeRedirect.value ? { name: 'login', query: { redirect: safeRedirect.value } } : { name: 'login' })

function validateField(field: RegisterField): boolean {
  const value = credentials[field]
  if (field === 'confirmPassword') {
    fieldErrors.confirmPassword = !value ? '请再次输入密码' : value !== credentials.password ? '两次输入的密码不一致' : ''
    return !fieldErrors.confirmPassword
  }
  const label = field === 'username' ? '用户名' : '密码'
  const minLength = field === 'username' ? 4 : 6
  const maxLength = field === 'username' ? 20 : 16
  if (!value.trim()) fieldErrors[field] = `${label}不能为空`
  else if (value.length < minLength || value.length > maxLength) fieldErrors[field] = `${label}长度必须在${minLength}到${maxLength}位之间`
  else fieldErrors[field] = ''
  return !fieldErrors[field]
}

function validateForm(): boolean {
  return validateField('username') && validateField('password') && validateField('confirmPassword')
}

function handleInput(field: RegisterField): void {
  requestError.value = ''
  if (fieldErrors[field]) validateField(field)
  if (field === 'password' && fieldErrors.confirmPassword) validateField('confirmPassword')
}

async function submit(): Promise<void> {
  requestError.value = ''
  if (!validateForm()) return
  isSubmitting.value = true
  try {
    await authStore.register({ username: credentials.username.trim(), password: credentials.password })
    credentials.password = ''
    credentials.confirmPassword = ''
    await router.replace(safeRedirect.value || '/workspace')
  } catch (error) {
    requestError.value = error instanceof ApiError ? error.message : '注册失败，请稍后重试。'
  } finally {
    isSubmitting.value = false
  }
}
</script>
