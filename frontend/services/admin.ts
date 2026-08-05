import type {
  AdminCategory,
  AdminCategoryInput,
  AdminInquiry,
  AdminInquiryFilters,
  AdminInquiryUpdate,
  AdminPage,
  AdminProduct,
  AdminProductFilters,
  AdminProductInput,
  AdminSession,
  CsrfTokenResponse,
  UploadPurpose
} from '../types/admin'

interface AdminRequestOptions {
  baseURL: string
  method: 'GET' | 'POST' | 'PUT' | 'DELETE'
  credentials: 'include'
  query?: Record<string, string>
  body?: unknown
  headers?: Record<string, string>
  responseType?: 'blob'
}

type AdminFetcher = <T>(path: string, options: AdminRequestOptions) => Promise<T>

interface RawApiError { statusCode?: number, status?: number, data?: { message?: string } }
interface RequestBehavior { redirectOnUnauthorized?: boolean }
interface AdminServiceOptions { onUnauthorized?: () => void | Promise<void> }

/** 页面只接收经过归一化的安全错误，内部响应细节不会直接呈现。 */
export class AdminApiError extends Error {
  constructor(public readonly statusCode: number, message: string) {
    super(message)
    this.name = 'AdminApiError'
  }
}

let csrfToken: CsrfTokenResponse | null = null
let csrfRequest: Promise<CsrfTokenResponse> | null = null
let unauthorizedRedirectStarted = false

export function resetAdminCsrfToken() {
  csrfToken = null
  csrfRequest = null
  unauthorizedRedirectStarted = false
}

/** 只允许单斜杠开头的站内地址，阻断协议相对地址和外部开放重定向。 */
export function safeAdminRedirect(value: unknown): string {
  return typeof value === 'string' && value.startsWith('/') && !value.startsWith('//') ? value : '/admin'
}

function queryOf(values: Record<string, string | number | boolean | undefined>) {
  // 与公共目录一致，必须传普通对象给 ofetch；URLSearchParams 在 query 选项中不会被序列化。
  const query: Record<string, string> = {}
  Object.entries(values).forEach(([name, value]) => {
    if (value !== undefined && value !== '') query[name] = String(value)
  })
  return query
}

function mappedError(error: unknown): AdminApiError {
  if (error instanceof AdminApiError) return error
  const raw = error as RawApiError
  const status = raw.statusCode ?? raw.status ?? 0
  const messages: Record<number, string> = {
    401: 'Your session has expired.',
    403: 'Your security token is no longer valid. Please try again.',
    429: 'Too many requests. Please try again later.'
  }
  const safeServerMessage = status === 400 || status === 404 || status === 409 || status === 413 ? raw.data?.message : undefined
  return new AdminApiError(status, safeServerMessage || messages[status] || 'The request could not be completed. Please try again.')
}

export function createAdminService(fetcher: AdminFetcher, baseURL: string, serviceOptions: AdminServiceOptions = {}) {
  async function reject(error: unknown, behavior: RequestBehavior): Promise<never> {
    const mapped = mappedError(error)
    if (mapped.statusCode === 401) {
      // 会话过期后旧 CSRF 已没有继续使用的意义；清除后避免下一次登录复用失效 Token。
      csrfToken = null
      csrfRequest = null
      if (behavior.redirectOnUnauthorized !== false && serviceOptions.onUnauthorized && !unauthorizedRedirectStarted) {
        unauthorizedRedirectStarted = true
        await serviceOptions.onUnauthorized()
      }
    }
    throw mapped
  }

  const get = async <T>(path: string, query?: Record<string, string>, responseType?: 'blob', behavior: RequestBehavior = {}): Promise<T> => {
    try {
      return await fetcher<T>(path, { baseURL, method: 'GET', credentials: 'include', query, responseType })
    } catch (error) {
      return reject(error, behavior)
    }
  }

  const ensureCsrf = async (behavior: RequestBehavior = {}): Promise<CsrfTokenResponse> => {
    if (csrfToken) return csrfToken
    if (!csrfRequest) {
      csrfRequest = get<CsrfTokenResponse>('/admin/auth/csrf', undefined, undefined, behavior).then((response) => {
        csrfToken = response
        return response
      }).finally(() => { csrfRequest = null })
    }
    return csrfRequest
  }

  const write = async <T>(path: string, method: 'POST' | 'PUT' | 'DELETE', body?: unknown, behavior: RequestBehavior = {}): Promise<T> => {
    const token = await ensureCsrf(behavior)
    try {
      return await fetcher<T>(path, {
        baseURL,
        method,
        credentials: 'include',
        body,
        headers: { [token.headerName]: token.token }
      })
    } catch (error) {
      if ((error as RawApiError).statusCode === 403) {
        csrfToken = null
        csrfRequest = null
      }
      return reject(error, behavior)
    }
  }

  return {
    getCsrf: ensureCsrf,
    getSession: (behavior: RequestBehavior = {}) => get<AdminSession>('/admin/auth/session', undefined, undefined, behavior),
    async login(body: { username: string, password: string }) {
      await write<AdminSession>('/admin/auth/login', 'POST', body, { redirectOnUnauthorized: false })
      const session = await get<AdminSession>('/admin/auth/session', undefined, undefined, { redirectOnUnauthorized: false })
      unauthorizedRedirectStarted = false
      return session
    },
    async logout() {
      try {
        await write<void>('/admin/auth/logout', 'POST', undefined, { redirectOnUnauthorized: false })
      } finally {
        resetAdminCsrfToken()
      }
    },
    changePassword: (body: { currentPassword: string, newPassword: string }) => write<void>('/admin/auth/password', 'PUT', body),

    getCategories: () => get<AdminCategory[]>('/admin/categories'),
    createCategory: (body: AdminCategoryInput) => write<AdminCategory>('/admin/categories', 'POST', body),
    updateCategory: (id: string, body: AdminCategoryInput) => write<AdminCategory>(`/admin/categories/${encodeURIComponent(id)}`, 'PUT', body),
    deleteCategory: (id: string) => write<void>(`/admin/categories/${encodeURIComponent(id)}`, 'DELETE'),

    getProducts: (filters: AdminProductFilters = {}) => get<AdminPage<AdminProduct>>('/admin/products', queryOf({
      keyword: filters.keyword?.trim(), categoryId: filters.categoryId, published: filters.published,
      page: filters.page, size: filters.size
    })),
    getProduct: (id: string) => get<AdminProduct>(`/admin/products/${encodeURIComponent(id)}`),
    createProduct: (body: AdminProductInput) => write<AdminProduct>('/admin/products', 'POST', body),
    updateProduct: (id: string, body: AdminProductInput) => write<AdminProduct>(`/admin/products/${encodeURIComponent(id)}`, 'PUT', body),
    deleteProduct: (id: string) => write<void>(`/admin/products/${encodeURIComponent(id)}`, 'DELETE'),

    async upload(file: File, purpose: UploadPurpose) {
      const body = new FormData()
      body.set('purpose', purpose)
      body.set('file', file)
      return write<{ url: string }>('/admin/uploads', 'POST', body)
    },

    getInquiries: (filters: AdminInquiryFilters = {}) => get<AdminPage<AdminInquiry>>('/admin/inquiries', queryOf({
      status: filters.status, keyword: filters.keyword?.trim(), page: filters.page, size: filters.size
    })),
    updateInquiry: (id: string, body: AdminInquiryUpdate) => write<AdminInquiry>(`/admin/inquiries/${encodeURIComponent(id)}`, 'PUT', body),
    exportInquiries: (filters: Pick<AdminInquiryFilters, 'status' | 'keyword'> = {}) => get<Blob>('/admin/inquiries/export.csv', queryOf({
      status: filters.status, keyword: filters.keyword?.trim()
    }), 'blob')
  }
}

/** 后台只在浏览器运行，固定使用同源公开 API 前缀以携带 HttpOnly Session Cookie。 */
export function useAdminService() {
  return createAdminService($fetch as AdminFetcher, '/api', {
    onUnauthorized: async () => {
      const current = safeAdminRedirect(`${window.location.pathname}${window.location.search}`)
      // 登录页和守卫请求显式禁用集中跳转；此判断再防御未来登录页新增普通管理请求造成循环。
      if (current.startsWith('/admin/login')) return
      await navigateTo(`/admin/login?redirect=${encodeURIComponent(current)}`, { replace: true })
    }
  })
}
