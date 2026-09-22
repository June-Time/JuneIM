import { ApiError, request } from '@/api/http'

/**
 * 后端 `FileConstant` 的校验规则，前端提前拦一次，避免走到服务端才报错。
 * （后端 `GlobalExceptionHandler` 没处理 `MaxUploadSizeExceededException`，
 *  超限时返回的是通用 "error"，本地先判断体验更好。）
 */
export const MAX_UPLOAD_NAME_LENGTH = 66
export const MAX_UPLOAD_SIZE = 10 * 1024 * 1024
/** 后端 `MAX_COMPRESSED_IMAGE_SIZE`：超过这个体积才会生成压缩图 */
export const COMPRESS_IMAGE_THRESHOLD = 66 * 1024

/** 上传超时，避免大文件把界面一直卡在"上传中" */
const UPLOAD_TIMEOUT_MS = 60 * 1000

/**
 * 后端 `ImageServiceImpl` 会用 `ImageIO.read()` 真正解码一次，
 * 解不出来就抛"文件不是有效图片"，所以这里只做前端能做的粗筛。
 */
export const IMAGE_ACCEPT = 'image/png,image/jpeg,image/gif,image/bmp,image/webp'

/** 后端 `ImageVo` */
export interface UploadedImage {
  /** 原图地址，对应 `ImageVo.imagePath` */
  imagePath: string
  /** 压缩图地址，对应 `ImageVo.compressedImagePath`；未压缩时后端会回填成原图 */
  compressedImagePath: string
  width: number
  height: number
}

function asNumber(value: unknown): number {
  return typeof value === 'number' && Number.isFinite(value) ? value : 0
}

function asText(value: unknown): string {
  return typeof value === 'string' ? value : ''
}

/**
 * `POST /image`（`multipart/form-data`，字段名固定为 `file`）
 *
 * 后端 `ImageController.upload(MultipartFile file)` 没有写 `@RequestParam`，
 * Spring 按参数名 `file` 绑定，所以 FormData 的 key 必须是 `file`。
 * 返回 `ImageVo`：原图、压缩图、宽高。
 */
export async function uploadImage(file: File): Promise<UploadedImage> {
  const formData = new FormData()
  formData.append('file', file)

  const response = await request<unknown>('/image', {
    method: 'POST',
    rawBody: formData,
    timeoutMs: UPLOAD_TIMEOUT_MS
  })

  if (!response || typeof response !== 'object') {
    throw new ApiError('图片上传响应格式不正确，请稍后重试。')
  }

  const data = response as Record<string, unknown>
  const imagePath = asText(data.imagePath)
  if (!imagePath) throw new ApiError('图片上传成功但后端没有返回 imagePath，请联系后端确认。')

  return {
    imagePath,
    compressedImagePath: asText(data.compressedImagePath) || imagePath,
    width: asNumber(data.width),
    height: asNumber(data.height)
  }
}

/** 上传接口返回的地址一定是 MinIO 的 http(s) 链接，用它来区分普通提示文案 */
function looksLikeUrl(value: string): boolean {
  return /^https?:\/\//i.test(value.trim())
}

/**
 * `POST /file`（`multipart/form-data`，字段名固定为 `file`）
 *
 * 后端签名是 `public Result<String> upload(@RequestParam("file") MultipartFile file)`，
 * 但方法体里写的是 `Result.ok(fileUrl)`。`Result` 同时重载了
 * `ok(String msg)` 和 `ok(R data)`，Java 在编译期会优先选中更具体的 `ok(String msg)`，
 * 所以**实际返回的是 `{"code":0,"msg":"<文件地址>","data":null}`，地址在 `msg` 里而不是 `data` 里**。
 *
 * 这里两种形状都兼容：优先读 `data`，读不到再看 `msg`。
 * 后端把 `Result.ok(fileUrl)` 改成 `Result.ok((Object) fileUrl)`（或直接返回 `Result<String>` 里的 data）
 * 之后，这个兼容分支也可以保留，不会有副作用。
 */
export async function uploadFile(file: File): Promise<string> {
  const formData = new FormData()
  formData.append('file', file)

  const response = await request<unknown>('/file', {
    method: 'POST',
    rawBody: formData,
    timeoutMs: UPLOAD_TIMEOUT_MS
  })

  if (typeof response === 'string' && response) return response

  if (response && typeof response === 'object') {
    const data = response as Record<string, unknown>
    if (typeof data.data === 'string' && data.data) return data.data
    // 命中 `Result.ok(String msg)` 重载时，文件地址落在 msg 字段
    if (typeof data.msg === 'string' && looksLikeUrl(data.msg)) return data.msg.trim()
  }

  throw new ApiError('文件上传成功但后端没有返回文件地址，请联系后端检查 /file 的返回结构。')
}

/** 对应后端 `FileConstant.MAX_FILE_NAME_LENGTH` / `MAX_IMAGE_NAME_LENGTH`（按原始文件名长度判断） */
export function isUploadNameValid(file: File): boolean {
  return file.name.length <= MAX_UPLOAD_NAME_LENGTH
}

export function isUploadSizeValid(file: File): boolean {
  return file.size <= MAX_UPLOAD_SIZE
}

export function formatFileSize(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes <= 0) return '0 B'
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 / 1024).toFixed(2)} MB`
}

export function isImageFile(file: File): boolean {
  return file.type.startsWith('image/')
}

/** 气泡/列表上展示用的文件名 */
export function fileNameFromUrl(url: string): string {
  const clean = (url || '').split('?')[0]
  const segments = clean.split('/')
  const last = segments[segments.length - 1] || '文件'
  try {
    return decodeURIComponent(last)
  } catch {
    return last
  }
}
