import type { ApiResult } from '@/types'

const API_BASE_URL = (process.env.VUE_APP_API_BASE_URL || '/api').replace(/\/$/, '')

export class ApiError extends Error {
  code: number
  status: number

  constructor(message: string, code = 50000, status = 0) {
    super(message)
    this.name = 'ApiError'
    this.code = code
    this.status = status
  }
}

export interface RequestOptions extends Omit<RequestInit, 'body'> {
  body?: unknown
  auth?: boolean
  /** 直接作为 fetch 的 body 发送（例如 FormData），不做 JSON 序列化 */
  rawBody?: BodyInit
  /** 超时时间（毫秒），到点后中止请求。上传大文件时很有用。 */
  timeoutMs?: number
}

export type UnauthorizedHandler = (error: ApiError) => void | Promise<void>

let unauthorizedHandler: UnauthorizedHandler | undefined

export function setUnauthorizedHandler(handler?: UnauthorizedHandler): void {
  unauthorizedHandler = handler
}

function getAccessToken(): string | null {
  try {
    const stored = localStorage.getItem('june-im-auth')
    if (!stored) return null
    return JSON.parse(stored).accessToken || null
  } catch {
    return null
  }
}

export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { body, rawBody, auth = true, headers, timeoutMs, ...requestInit } = options
  const requestHeaders = new Headers(headers)

  // FormData 必须让浏览器自己带 boundary，不能手动写 Content-Type。
  const isFormData = typeof FormData !== 'undefined' && rawBody instanceof FormData
  if (body !== undefined) requestHeaders.set('Content-Type', 'application/json')
  if (auth) {
    const token = getAccessToken()
    if (token) requestHeaders.set('Authorization', `Bearer ${token}`)
  }

  const controller = timeoutMs ? new AbortController() : undefined
  const timer = controller
    ? window.setTimeout(() => controller.abort(), timeoutMs)
    : undefined

  let response: Response
  try {
    response = await fetch(`${API_BASE_URL}${path}`, {
      ...requestInit,
      headers: requestHeaders,
      signal: controller?.signal ?? requestInit.signal,
      body: rawBody !== undefined
        ? rawBody
        : body === undefined
          ? undefined
          : JSON.stringify(body)
    })
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') {
      throw new ApiError('上传超时，请检查网络或换一个更小的文件。')
    }
    throw new ApiError('无法连接服务器，请检查后端服务是否已启动。')
  } finally {
    if (timer !== undefined) window.clearTimeout(timer)
  }

  if (isFormData && response.status === 413) {
    throw new ApiError('文件太大，服务器拒绝接收。', 413, 413)
  }

  if (response.status === 204) return undefined as T

  let result: ApiResult<T>
  try {
    result = await response.json() as ApiResult<T>
  } catch {
    throw new ApiError(
      response.ok ? '服务器响应格式不正确。' : `请求失败（${response.status}）`,
      response.status || 50000,
      response.status
    )
  }

  // 后端抛未捕获异常时返回的是 Spring 默认错误体（{timestamp,status,error,path}），
  // 既没有 code 也没有 msg，直接展示原始 JSON 对用户没有意义。
  if (result && typeof result === 'object' && typeof (result as unknown as Record<string, unknown>).code !== 'number') {
    if (isFormData && response.status >= 500) {
      // 上传接口 500 时，最常见的原因是后端 MultipartFile 参数没有写 @RequestParam("file")，
      // 编译时又没带 -parameters，Spring 拿不到参数名。提示得具体一点，方便定位。
      throw new ApiError('上传失败：后端返回 500。请检查控制器参数是否写成 @RequestParam("file") MultipartFile file。', 500, 500)
    }
    throw new ApiError(
      response.status >= 500 ? `服务器内部错误（${response.status}），请查看后端日志。` : '服务器响应格式不正确。',
      response.status || 50000,
      response.status
    )
  }

  if (!response.ok || result.code !== 0) {
    const error = new ApiError(
      result.msg || `请求失败（${response.status}）`,
      result.code || response.status || 50000,
      response.status
    )
    if (response.status === 401) await unauthorizedHandler?.(error)
    throw error
  }

  return result.data as T
}

export function getApiBaseUrl(): string {
  return API_BASE_URL
}
