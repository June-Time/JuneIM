/**
 * localStorage 在隐私模式或被策略禁用时会直接抛错，
 * 这里统一包一层，保证读取失败不会影响页面渲染。
 */
export function readJson<T>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key)
    if (!raw) return fallback
    const parsed: unknown = JSON.parse(raw)
    return parsed === null || parsed === undefined ? fallback : parsed as T
  } catch {
    return fallback
  }
}

export function writeJson(key: string, value: unknown): void {
  try {
    localStorage.setItem(key, JSON.stringify(value))
  } catch {
    // 存储不可用时只丢失本地缓存，不影响登录态和消息流转。
  }
}

export function removeKey(key: string): void {
  try {
    localStorage.removeItem(key)
  } catch {
    // 同上。
  }
}

export function removeKeysByPrefix(prefix: string): void {
  try {
    const keys: string[] = []
    for (let index = 0; index < localStorage.length; index += 1) {
      const key = localStorage.key(index)
      if (key && key.startsWith(prefix)) keys.push(key)
    }
    keys.forEach(key => localStorage.removeItem(key))
  } catch {
    // 同上。
  }
}
