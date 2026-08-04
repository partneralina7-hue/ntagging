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
  query?: URLSearchParams
  body?: unknown
  headers?: Record<string, string>
  responseType?: 'blob'
}

type AdminFetcher = <T>(path: string, options: AdminRequestOptions) => Promise<T>

interface RawApiError { statusCode?: number, status?: number, data?: { message?: string } }

/** 页面只接收经过归一化的安全错误，内部响应细节不会直接呈现。 */
export class AdminApiError extends Error {
  constructor(public readonly statusCode: number, message: string) {
    super(message)
    this.name = 'AdminApiError'
  }
}

let csrfToken: CsrfTokenResponse | null = null
let csrfRequest: Promise<CsrfTokenResponse> | null = null

export function resetAdminCsrfToken() {
  csrfToken = null
  csrfRequest = null
}

/** 只允许单斜杠开头的站内地址，阻断协议相对地址和外部开放重定向。 */
export function safeAdminRedirect(value: unknown): string {
  return typeof value === 'string' && value.startsWith('/') && !value.startsWith('//') ? value : '/admin'
}

function queryOf(values: Record<string, string | number | boolean | undefined>) {
  const query = new URLSearchParams()
  Object.entries(values).forEach(([name, value]) => {
    if (value !== undefined && value !== '') query.set(name, String(value))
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
  const safeServerMessage = status === 400 || status === 404 || status === 409 ? raw.data?.message : undefined
  return new AdminApiError(status, safeServerMessage || messages[status] || 'The request could not be completed. Please try again.')
}

export function createAdminService(fetcher: AdminFetcher, baseURL: string) {
  const get = async <T>(path: string, query?: URLSearchParams, responseType?: 'blob'): Promise<T> => {
    try {
      return await fetcher<T>(path, { baseURL, method: 'GET', credentials: 'include', query, responseType })
    } catch (error) {
      throw mappedError(error)
    }
  }

  const ensureCsrf = async (): Promise<CsrfTokenResponse> => {
    if (csrfToken) return csrfToken
    if (!csrfRequest) {
      csrfRequest = get<CsrfTokenResponse>('/admin/auth/csrf').then((response) => {
        csrfToken = response
        return response
      }).finally(() => { csrfRequest = null })
    }
    return csrfRequest
  }

  const write = async <T>(path: string, method: 'POST' | 'PUT' | 'DELETE', body?: unknown): Promise<T> => {
    const token = await ensureCsrf()
    try {
      return await fetcher<T>(path, {
        baseURL,
        method,
        credentials: 'include',
        body,
        headers: { [token.headerName]: token.token }
      })
    } catch (error) {
      if ((error as RawApiError).statusCode === 403) resetAdminCsrfToken()
      throw mappedError(error)
    }
  }

  return {
    getCsrf: ensureCsrf,
    getSession: () => get<AdminSession>('/admin/auth/session'),
    async login(body: { username: string, password: string }) {
      await write<AdminSession>('/admin/auth/login', 'POST', body)
      return get<AdminSession>('/admin/auth/session')
    },
    async logout() {
      try {
        await write<void>('/admin/auth/logout', 'POST')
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
  return createAdminService($fetch as AdminFetcher, '/api')
}
