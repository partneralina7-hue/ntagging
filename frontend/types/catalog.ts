export interface Category {
  id: string
  parentId: string | null
  name: string
  slug: string
  sortOrder: number
}

export interface ProductSummary {
  id: string
  categoryId: string
  categoryName: string
  categorySlug: string
  sku: string
  name: string
  slug: string
  summary: string | null
  mainImageUrl: string | null
  applications: string[]
  featured: boolean
}

export interface ProductDetail extends ProductSummary {
  description: string | null
  galleryImages: string[]
  features: string[]
  specifications: Record<string, string>
  documentUrl: string | null
  seoTitle: string | null
  seoDescription: string | null
}

export interface ProductPage {
  records: ProductSummary[]
  total: number
  page: number
  size: number
  totalPages: number
}

export interface ProductFilters {
  category?: string
  keyword?: string
  application?: string
  page?: number
  size?: number
}

export interface InquiryRequest {
  productId?: string
  name: string
  company: string
  country: string
  email: string
  phone: string
  quantity: string
  message: string
  website: string
}

export interface InquiryResponse {
  publicNumber: string
  message: string
}

export interface ApiErrorBody {
  message?: string
}
