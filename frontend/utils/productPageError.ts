import { createError } from '#app'

/** 兼容 ofetch、NuxtError 与底层 Response 的状态字段。 */
export function getHttpStatus(value: unknown): number | undefined {
  const candidate = value as { statusCode?: number, status?: number, response?: { status?: number } } | null
  return candidate?.statusCode ?? candidate?.status ?? candidate?.response?.status
}

/** 只有后端明确返回 404 才转换为路由级 404；网络和 5xx 必须保留页面内重试能力。 */
export function toProductRouteError(value: unknown) {
  return getHttpStatus(value) === 404
    ? createError({ statusCode: 404, statusMessage: 'Product not found' })
    : null
}
