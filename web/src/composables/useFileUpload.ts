import { ref } from 'vue'
import { ApiError } from '@/api/http'
import {
  IMAGE_ACCEPT,
  MAX_UPLOAD_NAME_LENGTH,
  MAX_UPLOAD_SIZE,
  formatFileSize,
  isImageFile,
  isUploadNameValid,
  isUploadSizeValid,
  uploadFile,
  uploadImage
} from '@/api/file'

export type UploadKind = 'image' | 'file'

export interface UploadPickerResult {
  kind: UploadKind
  /** 上传成功后可直接作为消息 content 的地址 */
  url: string
  /** 图片的压缩图地址（用于气泡里显示缩略图） */
  previewUrl?: string
  fileName: string
  fileSize: number
  width?: number
  height?: number
}

/**
 * 统一的"点按钮选文件 → 上传"逻辑。
 *
 * 对应后端两个接口：
 * - `POST /image` → `ImageController.upload` → `ImageVo{imagePath, compressedImagePath, width, height}`
 * - `POST /file`  → `FileController.upload(@RequestParam("file"))` → `Result<String>`（文件地址）
 *
 * 两个接口的 FormData 字段名都是 `file`，并且都只校验"文件名长度 <= 66"和"大小 <= 10M"。
 * 前端先本地拦一次，避免用户选完大文件白等一次请求。
 */
export function useFileUpload() {
  const isUploading = ref(false)
  const uploadError = ref('')
  /** 正在上传的文件名，用于按钮上的进度文案 */
  const uploadingName = ref('')

  let imageInput: HTMLInputElement | null = null
  let fileInput: HTMLInputElement | null = null

  function createInput(accept: string, multiple = false): HTMLInputElement {
    const input = document.createElement('input')
    input.type = 'file'
    input.accept = accept
    input.multiple = multiple
    input.style.display = 'none'
    // 放在 body 里而不是组件内，避免被 v-if / 过渡影响
    document.body.appendChild(input)
    return input
  }

  function disposeInput(input: HTMLInputElement | null): void {
    if (input && input.parentNode) input.parentNode.removeChild(input)
  }

  function validate(file: File): string {
    if (!isUploadNameValid(file)) {
      return `文件名不能超过 ${MAX_UPLOAD_NAME_LENGTH} 个字符（当前 ${file.name.length} 个）。`
    }
    if (!isUploadSizeValid(file)) {
      return `文件大小不能超过 ${formatFileSize(MAX_UPLOAD_SIZE)}（当前 ${formatFileSize(file.size)}）。`
    }
    return ''
  }

  /** 弹出选择框并等待用户选择，取消则 resolve([]) */
  function pick(kind: UploadKind): Promise<File[]> {
    return new Promise(resolve => {
      const input = kind === 'image' ? imageInput : fileInput
      if (!input) {
        resolve([])
        return
      }

      input.value = ''
      input.onchange = () => {
        resolve(input.files ? Array.from(input.files) : [])
      }
      input.click()
    })
  }

  async function runUpload(kind: UploadKind, file: File, keepBusy = false): Promise<UploadPickerResult | null> {
    uploadError.value = ''

    const invalid = validate(file)
    if (invalid) {
      uploadError.value = invalid
      return null
    }

    // 选了图片却走了"文件"按钮（或反过来）时，按图片接口处理更合适。
    const effectiveKind: UploadKind = kind === 'image' || isImageFile(file) ? 'image' : 'file'

    isUploading.value = true
    uploadingName.value = file.name

    try {
      if (effectiveKind === 'image') {
        const image = await uploadImage(file)
        return {
          kind: 'image',
          // 消息 content 存原图地址
          url: image.imagePath,
          // 压缩图只用于本地预览/缩略图场景
          previewUrl: image.compressedImagePath || image.imagePath,
          fileName: file.name,
          fileSize: file.size,
          width: image.width,
          height: image.height
        }
      }

      const url = await uploadFile(file)
      return { kind: 'file', url, fileName: file.name, fileSize: file.size }
    } catch (error) {
      uploadError.value = error instanceof ApiError ? error.message : '上传失败，请稍后重试。'
      return null
    } finally {
      if (!keepBusy) {
        isUploading.value = false
        uploadingName.value = ''
      }
    }
  }

  /** 点按钮选文件并上传；取消选择或失败返回 null */
  async function pickAndUpload(kind: UploadKind): Promise<UploadPickerResult | null> {
    if (isUploading.value) return null

    const files = await pick(kind)
    if (!files.length) return null

    return runUpload(kind, files[0])
  }

  /**
   * 点按钮选一批文件并逐个上传。
   * 图片支持多选（一次选中几张就连发几条），文件保持单选，避免误发一堆文件。
   */
  async function pickAndUploadBatch(kind: UploadKind): Promise<UploadPickerResult[]> {
    if (isUploading.value) return []

    const files = await pick(kind)
    if (!files.length) return []

    const selected = kind === 'image' ? files : files.slice(0, 1)
    const results: UploadPickerResult[] = []
    uploadError.value = ''
    isUploading.value = true

    try {
      for (const file of selected) {
        uploadingName.value = file.name
        const result = await runUpload(kind, file, true)
        if (result) results.push(result)
        // 单张失败就中断这一批，避免继续上传用户已经不想发的图
        else break
      }
    } finally {
      isUploading.value = false
      uploadingName.value = ''
    }

    return results
  }

  /** 拖拽 / 粘贴进来的文件直接上传 */
  async function uploadDropped(file: File): Promise<UploadPickerResult | null> {
    if (isUploading.value) return null
    return runUpload(isImageFile(file) ? 'image' : 'file', file)
  }

  function mount(): void {
    if (!imageInput) imageInput = createInput(IMAGE_ACCEPT, true)
    if (!fileInput) fileInput = createInput('', false)
  }

  function unmount(): void {
    disposeInput(imageInput)
    disposeInput(fileInput)
    imageInput = null
    fileInput = null
  }

  return {
    isUploading,
    uploadError,
    uploadingName,
    pickAndUpload,
    pickAndUploadBatch,
    uploadDropped,
    mount,
    unmount,
    clearError: () => { uploadError.value = '' }
  }
}
