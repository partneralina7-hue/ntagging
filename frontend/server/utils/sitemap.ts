import { buildCanonicalUrl, normalizeSiteUrl } from '../../utils/seo'
import { createError } from 'h3'

interface ProductPage {
  records: Array<{ slug: string }>
  page: number
  totalPages: number
}

type CatalogFetcher = <T>(url: string, options: { query: { page: number, size: number } }) => Promise<T>

const PUBLIC_PATHS = ['/', '/products', '/about', '/contact', '/privacy', '/cookies', '/terms']
const PAGE_SIZE = 48
const MAX_PAGES = 1_000
const MAX_SITEMAP_URLS = 50_000

function validateProductPage(response: unknown, requestedPage: number, expectedTotalPages: number | null): ProductPage {
  if (!response || typeof response !== 'object') {
    throw new Error('Catalog returned an invalid page.')
  }
  const page = response as Partial<ProductPage>
  if (!Array.isArray(page.records)
    || !Number.isInteger(page.page)
    || page.page !== requestedPage
    || !Number.isFinite(page.totalPages)
    || !Number.isInteger(page.totalPages)
    || page.totalPages! < 0
    || page.totalPages! > MAX_PAGES
    || (expectedTotalPages !== null && page.totalPages !== expectedTotalPages)
    || page.records.length > PAGE_SIZE
    || (page.totalPages === 0 && page.records.length > 0)) {
    throw new Error('Catalog pagination metadata is invalid or changed during traversal.')
  }
  if (page.records.some(product => !product || typeof product.slug !== 'string' || !product.slug.trim())) {
    throw new Error('Catalog returned an invalid product slug.')
  }
  return page as ProductPage
}

/** 目录分页大小锁定为后端允许的最大值 48，直到消费完响应声明的全部页。 */
export async function fetchPublishedProductSlugs(fetcher: CatalogFetcher, apiBaseInternal: string): Promise<string[]> {
  const slugs: string[] = []
  let requestedPage = 0
  let expectedTotalPages: number | null = null
  do {
    const rawResponse = await fetcher<unknown>(`${apiBaseInternal.replace(/\/$/, '')}/products`, {
      query: { page: requestedPage, size: PAGE_SIZE }
    })
    const response = validateProductPage(rawResponse, requestedPage, expectedTotalPages)
    expectedTotalPages ??= response.totalPages
    response.records.forEach(product => slugs.push(product.slug))
    requestedPage += 1
  } while (requestedPage < (expectedTotalPages ?? 0))
  return slugs
}

function escapeXml(value: string): string {
  return value.replace(/[&<>"']/g, character => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&apos;'
  })[character]!)
}

export function buildSitemapXml(siteUrl: string, productSlugs: string[]): string {
  const normalizedSiteUrl = normalizeSiteUrl(siteUrl)
  const urls = [...new Set([
    ...PUBLIC_PATHS.map(path => buildCanonicalUrl(normalizedSiteUrl, path)),
    ...productSlugs.map(slug => buildCanonicalUrl(normalizedSiteUrl, `/products/${encodeURIComponent(slug)}`))
  ])]
  if (urls.length > MAX_SITEMAP_URLS) {
    throw new Error('Sitemap exceeds the 50000 URL protocol limit.')
  }
  const entries = urls.map(url => `  <url><loc>${escapeXml(url)}</loc></url>`).join('\n')
  return `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n${entries}\n</urlset>\n`
}

/** 将目录故障稳定映射为 503，由真实路由直接复用，避免遗漏状态码处理。 */
export async function loadSitemapXml(
  fetcher: CatalogFetcher,
  apiBaseInternal: string,
  siteUrl: string
): Promise<string> {
  try {
    return buildSitemapXml(siteUrl, await fetchPublishedProductSlugs(fetcher, apiBaseInternal))
  } catch {
    throw createError({ statusCode: 503, statusMessage: 'Sitemap temporarily unavailable' })
  }
}
