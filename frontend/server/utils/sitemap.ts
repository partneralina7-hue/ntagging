import { buildCanonicalUrl, normalizeSiteUrl } from '../../utils/seo'
import { createError } from 'h3'

interface ProductPage {
  records: Array<{ slug: string }>
  total: number
  page: number
  size: number
  totalPages: number
}

interface PaginationExpectation {
  total: number
  size: number
  totalPages: number
}

type CatalogFetcher = <T>(url: string, options: { query: { page: number, size: number } }) => Promise<T>

const PUBLIC_PATHS = ['/', '/products', '/about', '/contact', '/privacy', '/cookies', '/terms']
const PAGE_SIZE = 48
const MAX_PAGES = 1_000
const MAX_SITEMAP_URLS = 50_000

function validateProductPage(
  response: unknown,
  requestedPage: number,
  expected: PaginationExpectation | null
): ProductPage {
  if (!response || typeof response !== 'object') {
    throw new Error('Catalog returned an invalid page.')
  }
  const page = response as Partial<ProductPage>
  const calculatedTotalPages = Number.isSafeInteger(page.total) && page.total! >= 0
    ? Math.ceil(page.total! / PAGE_SIZE)
    : -1
  if (!Array.isArray(page.records)
    || !Number.isSafeInteger(page.total)
    || page.total! < 0
    || !Number.isInteger(page.page)
    || page.page !== requestedPage
    || page.size !== PAGE_SIZE
    || !Number.isFinite(page.totalPages)
    || !Number.isInteger(page.totalPages)
    || page.totalPages! < 0
    || page.totalPages! > MAX_PAGES
    || page.totalPages !== calculatedTotalPages
    || (expected !== null && (
      page.total !== expected.total
      || page.size !== expected.size
      || page.totalPages !== expected.totalPages
    ))) {
    throw new Error('Catalog pagination metadata is invalid or changed during traversal.')
  }
  const expectedRecordCount = page.total === 0
    ? 0
    : page.page === page.totalPages! - 1
      ? page.total - page.page! * PAGE_SIZE
      : PAGE_SIZE
  if (page.records.length !== expectedRecordCount) {
    throw new Error('Catalog page record count does not match its pagination metadata.')
  }
  if (page.records.some(product => !product || typeof product.slug !== 'string' || !product.slug.trim())) {
    throw new Error('Catalog returned an invalid product slug.')
  }
  return page as ProductPage
}

/** 目录分页大小锁定为后端允许的最大值 48，直到消费完响应声明的全部页。 */
export async function fetchPublishedProductSlugs(fetcher: CatalogFetcher, apiBaseInternal: string): Promise<string[]> {
  const slugs: string[] = []
  const uniqueSlugs = new Set<string>()
  let requestedPage = 0
  let expected: PaginationExpectation | null = null
  do {
    const rawResponse = await fetcher<unknown>(`${apiBaseInternal.replace(/\/$/, '')}/products`, {
      query: { page: requestedPage, size: PAGE_SIZE }
    })
    const response = validateProductPage(rawResponse, requestedPage, expected)
    expected ??= { total: response.total, size: response.size, totalPages: response.totalPages }
    for (const product of response.records) {
      if (uniqueSlugs.has(product.slug)) {
        throw new Error('Catalog returned a duplicate product slug.')
      }
      uniqueSlugs.add(product.slug)
      slugs.push(product.slug)
    }
    requestedPage += 1
  } while (requestedPage < (expected?.totalPages ?? 0))
  if (expected === null || slugs.length !== expected.total || uniqueSlugs.size !== expected.total) {
    throw new Error('Catalog traversal did not return the declared number of unique products.')
  }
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
