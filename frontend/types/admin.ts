/** 管理后台仅使用字符串 ID，避免 JavaScript 数值精度破坏数据库主键。 */
export interface AdminSession { username: string }
export interface CsrfTokenResponse { headerName: string, token: string }

export interface AdminCategory {
  id: string
  parentId: string | null
  name: string
  slug: string
  sortOrder: number
  published: boolean
}

export type AdminCategoryInput = Omit<AdminCategory, 'id'>

export interface AdminProduct {
  id: string
  categoryId: string
  categoryName: string
  sku: string
  name: string
  slug: string
  summary: string
  description: string
  mainImageUrl: string
  galleryImages: string[]
  features: string[]
  specifications: Record<string, string>
  applications: string[]
  documentUrl: string
  featured: boolean
  sortOrder: number
  published: boolean
  seoTitle: string
  seoDescription: string
  createdAt: string
  updatedAt: string
}

export type AdminProductInput = Omit<AdminProduct, 'id' | 'categoryName' | 'createdAt' | 'updatedAt'>

export interface AdminProductFilters {
  keyword?: string
  categoryId?: string
  published?: boolean
  page?: number
  size?: number
}

export interface AdminPage<T> {
  records: T[]
  total: number
  page: number
  size: number
  totalPages: number
}

export type InquiryStatus = 'NEW' | 'IN_PROGRESS' | 'QUOTED' | 'CLOSED' | 'SPAM'

export interface AdminInquiry {
  id: string
  publicNumber: string
  productId: string | null
  productSku: string | null
  productName: string | null
  name: string
  company: string
  country: string
  email: string
  phone: string
  quantity: string
  message: string
  status: InquiryStatus
  internalNotes: string
  createdAt: string
  updatedAt: string
}

export interface AdminInquiryFilters {
  status?: InquiryStatus | ''
  keyword?: string
  page?: number
  size?: number
}

export interface AdminInquiryUpdate { status: InquiryStatus, internalNotes: string }
export type UploadPurpose = 'PRODUCT_IMAGE' | 'PRODUCT_DOCUMENT'
