import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { ApiError } from '@/api/http'
import {
  login as loginRequest,
  logout as logoutRequest,
  refreshAccessToken as refreshAccessTokenRequest,
  register as registerRequest
} from '@/api/auth'
import {
  getCurrentUser,
  updateCurrentUser,
  updatePassword as updatePasswordRequest
} from '@/api/user'
import type { LoginCredentials, RegisterCredentials } from '@/api/auth'
import type {
  AuthTokens,
  PasswordCredentials,
  RefreshTokens,
  UserProfile,
  UserSummary
} from '@/types'

const STORAGE_KEY = 'june-im-auth'
const TOKEN_REFRESH_LEAD_MS = 60 * 1000
const TOKEN_REFRESH_RETRY_MS = 30 * 1000
const MAX_TIMEOUT_MS = 2_147_483_647

interface AuthState extends Partial<AuthTokens> {
  user?: UserSummary
}

function readStoredState(): AuthState {
  try {
    const stored = localStorage.getItem(STORAGE_KEY)
    const parsed: unknown = stored ? JSON.parse(stored) : undefined
    return parsed && typeof parsed === 'object' ? parsed as AuthState : {}
  } catch {
    return {}
  }
}

function removeStoredState(): void {
  try {
    localStorage.removeItem(STORAGE_KEY)
  } catch {
    // Keep the in-memory session usable when browser storage is unavailable.
  }
}

function getTokenExpiration(token: string): number | null {
  try {
    const payload = token.split('.')[1]
    if (!payload) return null

    const base64 = payload.replace(/-/g, '+').replace(/_/g, '/')
    const padded = base64.padEnd(base64.length + (4 - base64.length % 4) % 4, '=')
    const data: unknown = JSON.parse(atob(padded))

    if (!data || typeof data !== 'object') return null
    const expiresAt = (data as Record<string, unknown>).exp
    return typeof expiresAt === 'number' && Number.isFinite(expiresAt)
      ? expiresAt * 1000
      : null
  } catch {
    return null
  }
}

function isAccessTokenUsable(token: unknown): token is string {
  if (typeof token !== 'string' || !token) return false

  const expiresAt = getTokenExpiration(token)
  return expiresAt !== null && expiresAt > Date.now()
}

function isRefreshTokenUsable(token: unknown): token is string {
  return isAccessTokenUsable(token)
}

function isStoredSession(state: AuthState): state is AuthState & AuthTokens {
  return isAccessTokenUsable(state.accessToken)
    && isRefreshTokenUsable(state.refreshToken)
    && typeof state.userId === 'number'
    && Number.isFinite(state.userId)
    && typeof state.username === 'string'
}

export const useAuthStore = defineStore('auth', () => {
  const stored = readStoredState()
  const hasStoredSession = isStoredSession(stored)

  if (!hasStoredSession) removeStoredState()

  const accessToken = ref(hasStoredSession ? stored.accessToken : '')
  const refreshToken = ref(hasStoredSession ? stored.refreshToken : '')
  const userId = ref<number | undefined>(hasStoredSession ? stored.userId : undefined)
  const username = ref(hasStoredSession ? stored.username : '')
  const user = ref<UserSummary | undefined>(hasStoredSession ? stored.user : undefined)
  const expiryTick = ref(0)
  let expiryTimer: ReturnType<typeof window.setTimeout> | undefined
  let refreshPromise: Promise<void> | undefined
  let refreshPromiseToken = ''

  const isAuthenticated = computed(() => {
    expiryTick.value
    return isAccessTokenUsable(accessToken.value)
  })

  function persist(): void {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify({
        accessToken: accessToken.value,
        refreshToken: refreshToken.value,
        userId: userId.value,
        username: username.value,
        user: user.value
      }))
    } catch {
      // A blocked localStorage must not turn a successful login into an error.
    }
  }

  function stopExpiryTimer(): void {
    if (expiryTimer !== undefined) {
      window.clearTimeout(expiryTimer)
      expiryTimer = undefined
    }
  }

  function scheduleExpiryCheck(): void {
    stopExpiryTimer()

    const expiresAt = getTokenExpiration(accessToken.value)
    if (expiresAt === null) return

    const refreshAt = expiresAt - TOKEN_REFRESH_LEAD_MS
    const delay = Math.min(Math.max(refreshAt - Date.now(), 0), MAX_TIMEOUT_MS)
    expiryTimer = window.setTimeout(() => {
      expiryTick.value += 1
      void refreshBeforeExpiry()
    }, delay)
  }

  function setTokens(tokens: AuthTokens): void {
    accessToken.value = tokens.accessToken
    refreshToken.value = tokens.refreshToken
    userId.value = tokens.userId
    username.value = tokens.username
    user.value = { userId: tokens.userId, username: tokens.username }
    persist()
    scheduleExpiryCheck()
  }

  function setRefreshTokens(tokens: RefreshTokens): void {
    accessToken.value = tokens.accessToken
    refreshToken.value = tokens.refreshToken
    persist()
    scheduleExpiryCheck()
    expiryTick.value += 1
  }

  function setUser(nextUser: UserSummary): void {
    user.value = nextUser
    persist()
  }

  function mergeProfile(profile: UserProfile): void {
    const nextUser: UserSummary = {
      userId: userId.value,
      username: username.value,
      nickname: profile.nickname,
      avatar: profile.avatar,
      gender: profile.gender === null ? undefined : profile.gender,
      signature: profile.signature
    }

    setUser(nextUser)
  }

  function clear(): void {
    stopExpiryTimer()
    accessToken.value = ''
    refreshToken.value = ''
    userId.value = undefined
    username.value = ''
    user.value = undefined
    removeStoredState()
  }

  async function login(credentials: LoginCredentials): Promise<void> {
    const tokens = await loginRequest(credentials)
    setTokens(tokens)
  }

  async function register(credentials: RegisterCredentials): Promise<void> {
    const tokens = await registerRequest(credentials)
    setTokens(tokens)
  }

  async function loadProfile(): Promise<UserProfile> {
    const profile = await getCurrentUser()
    mergeProfile(profile)
    return profile
  }

  async function updateProfile(profile: UserProfile): Promise<void> {
    await updateCurrentUser(profile)
    mergeProfile(profile)
  }

  async function updatePassword(credentials: PasswordCredentials): Promise<void> {
    await updatePasswordRequest(credentials)
  }

  async function refresh(): Promise<void> {
    const currentRefreshToken = refreshToken.value
    if (!isRefreshTokenUsable(currentRefreshToken)) {
      clear()
      throw new Error('刷新令牌已失效，请重新登录。')
    }

    if (refreshPromise && refreshPromiseToken === currentRefreshToken) {
      return refreshPromise
    }

    refreshPromiseToken = currentRefreshToken
    const pendingRefresh = (async () => {
      try {
        const tokens = await refreshAccessTokenRequest(currentRefreshToken)

        // Do not let a response from a pre-logout request restore a cleared session.
        if (refreshToken.value === currentRefreshToken) {
          setRefreshTokens(tokens)
        }
      } catch (error) {
        if (isRefreshSessionInvalid(error)) clear()
        throw error
      }
    })()

    refreshPromise = pendingRefresh
    pendingRefresh.then(
      () => {
        if (refreshPromise === pendingRefresh) {
          refreshPromise = undefined
          refreshPromiseToken = ''
        }
      },
      () => {
        if (refreshPromise === pendingRefresh) {
          refreshPromise = undefined
          refreshPromiseToken = ''
        }
      }
    )

    return pendingRefresh
  }

  async function refreshBeforeExpiry(): Promise<void> {
    if (!accessToken.value || !refreshToken.value) {
      clear()
      return
    }

    try {
      await refresh()
    } catch (error) {
      if (isRefreshSessionInvalid(error)) {
        clear()
        return
      }

      const accessUsable = isAccessTokenUsable(accessToken.value)
      const refreshUsable = isRefreshTokenUsable(refreshToken.value)

      if (!accessUsable || !refreshUsable) {
        clear()
        return
      }

      expiryTimer = window.setTimeout(() => {
        void refreshBeforeExpiry()
      }, TOKEN_REFRESH_RETRY_MS)
    }
  }

  function isRefreshSessionInvalid(error: unknown): boolean {
    return error instanceof ApiError && /过期|未登录|不存在/.test(error.message)
  }

  async function logout(): Promise<void> {
    try {
      if (accessToken.value) await logoutRequest()
    } catch {
      // Local logout must complete even if the backend is unavailable.
    } finally {
      clear()
    }
  }

  if (hasStoredSession) scheduleExpiryCheck()

  return {
    accessToken,
    refreshToken,
    userId,
    username,
    user,
    isAuthenticated,
    setTokens,
    setUser,
    clear,
    login,
    register,
    loadProfile,
    updateProfile,
    updatePassword,
    refresh,
    logout
  }
})
