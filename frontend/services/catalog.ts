import type {
  Category,
  InquiryRequest,
  InquiryResponse,
  ProductDetail,
  ProductFilters,
  ProductPage
} from '../types/catalog'

interface CatalogRequestOptions {
  baseURL: string
  method: 'GET' | 'POST'
  query?: Record<string, string>
  body?: InquiryRequest
}

type Fetcher = <T>(request: string, options: CatalogRequestOptions) => Promise<T>

/**
 * 以依赖注入方式集中目录 API 形状。测试可替换网络传输，但请求路径、查询参数与请求体
 * 仍由真实服务代码生成，避免页面各自拼接 URL 或复制接口契约。
 */
export function createCatalogService(fetcher: Fetcher, baseURL: string) {
  return {
    getCategories: () => fetcher<Category[]>('/categories', { baseURL, method: 'GET' }),

    getProducts(filters: ProductFilters = {}) {
      // ofetch 的 query 选项必须是普通对象；URLSearchParams 会被 ufo.withQuery 当作空对象忽略。
      const query: Record<string, string> = {}
      const values: Array<[string, string | number | undefined]> = [
        ['category', filters.category?.trim() || undefined],
        ['keyword', filters.keyword?.trim() || undefined],
        ['application', filters.application?.trim() || undefined],
        ['page', filters.page],
        ['size', filters.size]
      ]
      values.forEach(([name, value]) => {
        if (value !== undefined) query[name] = String(value)
      })
      return fetcher<ProductPage>('/products', { baseURL, method: 'GET', query })
    },

    getProduct(slug: string) {
      return fetcher<ProductDetail>(`/products/${encodeURIComponent(slug)}`, { baseURL, method: 'GET' })
    },

    submitInquiry(body: InquiryRequest) {
      return fetcher<InquiryResponse>('/inquiries', { baseURL, method: 'POST', body })
    }
  }
}

/** SSR 访问容器内部地址，浏览器使用同源公开前缀，避免把内网主机暴露给客户端。 */
export function useCatalogService() {
  const config = useRuntimeConfig()
  const baseURL = import.meta.server ? config.apiBaseInternal : config.public.apiBase
  return createCatalogService($fetch as Fetcher, baseURL)
}
