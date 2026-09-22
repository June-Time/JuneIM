<template>
  <main class="auth-page">
    <section class="auth-card" aria-labelledby="login-title">
      <div class="auth-brand"><span>J</span> JuneIM</div>
      <p class="eyebrow">WELCOME BACK</p>
      <h1 id="login-title">回到你的消息空间</h1>
      <p class="auth-description">使用 JuneIM 账号登录，继续你的对话。</p>

      <form class="auth-form" novalidate @submit.prevent="submit">
        <div class="form-field" :class="{ 'form-field--invalid': fieldErrors.username }">
          <label for="username">用户名</label>
          <input
            id="username"
            v-model="credentials.username"
            class="auth-input"
            name="username"
            type="text"
            autocomplete="username"
            minlength="4"
            maxlength="20"
            :aria-invalid="Boolean(fieldErrors.username)"
            aria-describedby="username-error"
            :disabled="isSubmitting"
            @blur="validateField('username')"
            @input="handleInput('username')"
          />
          <p id="username-error" class="field-error" aria-live="polite">{{ fieldErrors.username }}</p>
        </div>

        <div class="form-field" :class="{ 'form-field--invalid': fieldErrors.password }">
          <label for="password">密码</label>
          <div class="password-control">
            <input
              id="password"
              v-model="credentials.password"
              class="auth-input auth-input--password"
              name="password"
              :type="isPasswordVisible ? 'text' : 'password'"
              autocomplete="current-password"
              minlength="6"
              maxlength="16"
              :aria-invalid="Boolean(fieldErrors.password)"
              aria-describedby="password-error"
              :disabled="isSubmitting"
              @blur="validateField('password')"
              @input="handleInput('password')"
            />
            <button
              class="password-toggle"
              type="button"
              :aria-label="isPasswordVisible ? '隐藏密码' : '显示密码'"
              :aria-pressed="isPasswordVisible"
              :disabled="isSubmitting"
              @click="isPasswordVisible = !isPasswordVisible"
            >
              {{ isPasswordVisible ? '隐藏' : '显示' }}
            </button>
          </div>
          <p id="password-error" class="field-error" aria-live="polite">{{ fieldErrors.password }}</p>
        </div>

        <p v-if="requestError" class="auth-request-error" role="alert">{{ requestError }}</p>

        <button class="primary-button primary-button--full auth-submit" type="submit" :disabled="isSubmitting">
          <span v-if="isSubmitting" class="button-spinner" aria-hidden="true"></span>
          <span>{{ isSubmitting ? '正在登录' : '登录' }}</span>
          <span v-if="!isSubmitting" aria-hidden="true">↗</span>
        </button>
      </form>

      <p class="auth-switch">还没有账号？ <RouterLink :to="registerRoute">创建账号</RouterLink></p>
      <div class="auth-note"><span class="status-dot"></span>安全连接已就绪</div>
    </section>
  </main>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError } from '@/api/http'
import type { LoginCredentials } from '@/api/auth'
import { useAuthStore } from '@/stores/auth'

type LoginField = keyof LoginCredentials

const router = useRouter()
const route = useRoute()
const authStore = useAuthStore()

const credentials = reactive<LoginCredentials>({
  username: '',
  password: ''
})
const fieldErrors = reactive<Record<LoginField, string>>({
  username: '',
  password: ''
})
const isPasswordVisible = ref(false)
const isSubmitting = ref(false)
const requestError = ref('')

const safeRedirect = computed(() => {
  const redirect = route.query.redirect
  if (typeof redirect !== 'string') return undefined
  if (!redirect.startsWith('/') || redirect.startsWith('//') || redirect.includes('\\')) return undefined
  return redirect
})

const registerRoute = computed(() => safeRedirect.value
  ? { name: 'register', query: { redirect: safeRedirect.value } }
  : { name: 'register' })

function validateField(field: LoginField): boolean {
  const value = credentials[field]
  const label = field === 'username' ? '用户名' : '密码'
  const minLength = field === 'username' ? 4 : 6
  const maxLength = field === 'username' ? 20 : 16

  if (!value.trim()) {
    fieldErrors[field] = `${label}不能为空`
    return false
  }

  if (value.length < minLength || value.length > maxLength) {
    fieldErrors[field] = `${label}长度必须在${minLength}到${maxLength}位之间`
    return false
  }

  fieldErrors[field] = ''
  return true
}

function validateForm(): boolean {
  return validateField('username') && validateField('password')
}

function handleInput(field: LoginField): void {
  requestError.value = ''
  if (fieldErrors[field]) validateField(field)
}

function getRedirectPath(): string {
  return safeRedirect.value || '/workspace'
}

async function submit(): Promise<void> {
  requestError.value = ''
  if (!validateForm()) return

  isSubmitting.value = true
  try {
    await authStore.login({ ...credentials })
    credentials.password = ''
    await router.replace(getRedirectPath())
  } catch (error) {
    requestError.value = error instanceof ApiError
      ? error.message
      : '登录失败，请稍后重试。'
  } finally {
    isSubmitting.value = false
  }
}
</script>
