import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { useAuthStore } from '@/stores/auth'
import type { GroupMessage, PrivateMessage, SocketFrame, SocketFrameType, SocketStatus } from '@/types'

/** 对应后端 `MessageType` 枚举 */
const FRAME_LOGIN: SocketFrameType = 0
const FRAME_HEARTBEAT: SocketFrameType = 1
const FRAME_PRIVATE_MESSAGE: SocketFrameType = 2
const FRAME_GROUP_MESSAGE: SocketFrameType = 3

/** 后端 `WebSocketServer` 固定监听 8090，路径由 WebSocketServerProtocolHandler("/im") 决定 */
const DEFAULT_SOCKET_BASE = 'ws://localhost:8090/im'
const SOCKET_PATH = '/im'

/** 后端注释要求客户端每 30 秒发一次心跳（IdleStateHandler 读空闲 600 秒断开） */
const HEARTBEAT_INTERVAL_MS = 30 * 1000
/** 心跳帧发出后多久没收到回包就认为连接已经僵死 */
const HEARTBEAT_TIMEOUT_MS = 75 * 1000
const RECONNECT_BASE_DELAY_MS = 1000
const RECONNECT_MAX_DELAY_MS = 30 * 1000
/** 业务错误码，与后端 WebSocket 关闭码区分开 */
const CLOSE_MANUAL = 4000
const CLOSE_TOKEN_REFRESH = 4001

function resolveSocketUrl(): string {
  const configured = (process.env.VUE_APP_WS_BASE_URL || '').trim()
  const base = configured || DEFAULT_SOCKET_BASE

  if (/^wss?:\/\//i.test(base)) return base

  // 允许只配置 http(s) 域名，这里补上协议和默认路径。
  const withProtocol = /^https?:\/\//i.test(base)
    ? base.replace(/^http/i, 'ws')
    : `ws://${base}`

  return withProtocol.endsWith(SOCKET_PATH) ? withProtocol : `${withProtocol.replace(/\/$/, '')}${SOCKET_PATH}`
}

export const useSocketStore = defineStore('socket', () => {
  const authStore = useAuthStore()

  const status = ref<SocketStatus>('idle')
  const authenticated = ref(false)
  const lastError = ref('')
  const retryCount = ref(0)
  const lastHeartbeatAt = ref(0)

  const lastFrameRevision = ref(0)
  const lastPrivateMessage = ref<PrivateMessage | null>(null)
  const lastGroupRevision = ref(0)
  const lastGroupMessage = ref<GroupMessage | null>(null)

  let socket: WebSocket | null = null
  let heartbeatTimer: ReturnType<typeof window.setInterval> | undefined
  let reconnectTimer: ReturnType<typeof window.setTimeout> | undefined
  let heartbeatSentAt = 0
  let pendingConnect = false

  const isOnline = computed(() => status.value === 'online' && authenticated.value)
  const statusLabel = computed(() => {
    if (status.value === 'online') return '实时连接已建立'
    if (status.value === 'connecting') return '正在连接服务器…'
    if (status.value === 'authenticating') return '正在校验登录状态…'
    if (status.value === 'offline') return '实时连接已断开'
    return '实时连接未启动'
  })

  function clearReconnectTimer(): void {
    if (reconnectTimer !== undefined) {
      window.clearTimeout(reconnectTimer)
      reconnectTimer = undefined
    }
  }

  function stopHeartbeat(): void {
    if (heartbeatTimer !== undefined) {
      window.clearInterval(heartbeatTimer)
      heartbeatTimer = undefined
    }
  }

  function sendFrame(type: SocketFrameType, data?: unknown): boolean {
    if (!socket || socket.readyState !== WebSocket.OPEN) return false

    try {
      socket.send(JSON.stringify(data === undefined ? { type } : { type, data }))
      return true
    } catch {
      return false
    }
  }

  function sendLoginFrame(): void {
    const token = authStore.accessToken
    if (!token) return

    status.value = 'authenticating'
    // 后端 LoginMessageProcessor 要求 token 不带 "Bearer " 前缀。
    sendFrame(FRAME_LOGIN, { token })
  }

  function sendHeartbeat(): void {
    if (!authenticated.value) return
    if (sendFrame(FRAME_HEARTBEAT, {})) heartbeatSentAt = Date.now()
  }

  function startHeartbeat(): void {
    stopHeartbeat()
    heartbeatSentAt = Date.now()
    sendHeartbeat()

    const tick = HEARTBEAT_INTERVAL_MS / 3
    heartbeatTimer = window.setInterval(() => {
      if (!authenticated.value) return

      // 上一个心跳帧长时间没有回包，说明连接已经不可用，直接重建。
      if (heartbeatSentAt > 0 && Date.now() - heartbeatSentAt > HEARTBEAT_TIMEOUT_MS) {
        stopHeartbeat()
        lastError.value = '实时连接心跳超时，正在重新连接…'
        scheduleReconnect(true)
        return
      }

      if (Date.now() - heartbeatSentAt >= HEARTBEAT_INTERVAL_MS) sendHeartbeat()
    }, tick)
  }

  function scheduleReconnect(force = false): void {
    if (!authStore.isAuthenticated) return
    if (reconnectTimer !== undefined && !force) return

    clearReconnectTimer()

    const delay = Math.min(RECONNECT_BASE_DELAY_MS * 2 ** retryCount.value, RECONNECT_MAX_DELAY_MS)
    retryCount.value += 1

    reconnectTimer = window.setTimeout(() => {
      reconnectTimer = undefined
      connect()
    }, delay)
  }

  function teardown(code: number, reason: string): void {
    stopHeartbeat()
    authenticated.value = false
    heartbeatSentAt = 0

    const current = socket
    socket = null
    if (!current) return

    try {
      if (current.readyState === WebSocket.OPEN || current.readyState === WebSocket.CONNECTING) {
        current.close(code, reason)
      }
    } catch {
      // 连接已处于不可关闭状态时忽略。
    }
  }

  function handleFrame(frame: SocketFrame): void {
    if (!frame || typeof frame.type !== 'number') return

    if (frame.type === FRAME_LOGIN) {
      authenticated.value = true
      status.value = 'online'
      retryCount.value = 0
      lastError.value = ''
      startHeartbeat()
      return
    }

    if (frame.type === FRAME_HEARTBEAT) {
      lastHeartbeatAt.value = Date.now()
      heartbeatSentAt = Date.now()
      return
    }

    if (frame.type === FRAME_PRIVATE_MESSAGE) {
      const data = frame.data
      if (!data || typeof data !== 'object') return

      const message = data as Record<string, unknown>
      if (typeof message.senderId !== 'number' || typeof message.receiverId !== 'number') return

      lastPrivateMessage.value = {
        id: typeof message.id === 'number' ? message.id : 0,
        senderId: message.senderId,
        receiverId: message.receiverId,
        contentType: message.contentType === 2 ? 2 : message.contentType === 3 ? 3 : 1,
        content: typeof message.content === 'string' ? message.content : '',
        status: typeof message.status === 'number' ? message.status as PrivateMessage['status'] : 0,
        sendTime: typeof message.sendTime === 'string' ? message.sendTime : ''
      }
      lastFrameRevision.value += 1
      return
    }

    if (frame.type === FRAME_GROUP_MESSAGE) {
      const data = frame.data
      if (!data || typeof data !== 'object') return

      const message = data as Record<string, unknown>
      if (typeof message.senderId !== 'number' || typeof message.groupId !== 'number') return

      lastGroupMessage.value = {
        id: typeof message.id === 'number' ? message.id : 0,
        senderId: message.senderId,
        groupId: message.groupId,
        contentType: message.contentType === 2 ? 2 : message.contentType === 3 ? 3 : 1,
        content: typeof message.content === 'string' ? message.content : '',
        status: typeof message.status === 'number' ? message.status as GroupMessage['status'] : 0,
        sendTime: typeof message.sendTime === 'string' ? message.sendTime : ''
      }
      lastGroupRevision.value += 1
    }
  }

  function connect(): void {
    if (!authStore.isAuthenticated) return
    if (pendingConnect) return
    if (socket && (socket.readyState === WebSocket.OPEN || socket.readyState === WebSocket.CONNECTING)) return

    clearReconnectTimer()
    status.value = 'connecting'
    pendingConnect = true

    let next: WebSocket
    try {
      next = new WebSocket(resolveSocketUrl())
    } catch {
      pendingConnect = false
      status.value = 'offline'
      lastError.value = '实时连接地址不正确，请检查 VUE_APP_WS_BASE_URL。'
      return
    }

    socket = next

    next.onopen = () => {
      pendingConnect = false
      sendLoginFrame()
    }

    next.onmessage = (event: MessageEvent<string>) => {
      if (typeof event.data !== 'string') return

      try {
        const frame = JSON.parse(event.data) as SocketFrame
        handleFrame(frame)
      } catch {
        // 非法帧直接忽略，不能让它打断后续消息。
      }
    }

    next.onerror = () => {
      // 具体原因由 onclose 统一处理，这里只记录状态。
      lastError.value = '实时连接出现异常。'
    }

    next.onclose = (event: CloseEvent) => {
      pendingConnect = false
      if (socket === next) socket = null

      const wasAuthenticated = authenticated.value
      stopHeartbeat()
      authenticated.value = false
      heartbeatSentAt = 0

      if (event.code === CLOSE_MANUAL || event.code === CLOSE_TOKEN_REFRESH) {
        status.value = 'idle'
        return
      }

      status.value = 'offline'
      lastError.value = wasAuthenticated
        ? '实时连接已断开，正在尝试重连…'
        : '无法建立实时连接，请确认后端 Netty 服务（8090）已启动。'

      scheduleReconnect()
    }
  }

  function disconnect(): void {
    clearReconnectTimer()
    retryCount.value = 0
    lastError.value = ''
    teardown(CLOSE_MANUAL, 'manual-disconnect')
    status.value = 'idle'
  }

  /** access token 自动续期后，旧连接上的身份已经失效，需要重新登录一次。 */
  function reconnectWithCurrentToken(): void {
    if (!authStore.isAuthenticated) return
    if (status.value !== 'online' && status.value !== 'authenticating') return

    teardown(CLOSE_TOKEN_REFRESH, 'token-refreshed')
    clearReconnectTimer()
    connect()
  }

  return {
    status,
    authenticated,
    isOnline,
    statusLabel,
    lastError,
    retryCount,
    lastHeartbeatAt,
    lastFrameRevision,
    lastPrivateMessage,
    lastGroupRevision,
    lastGroupMessage,
    connect,
    disconnect,
    reconnectWithCurrentToken,
    sendHeartbeat
  }
})
