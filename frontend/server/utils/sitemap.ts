import { buildCanonicalUrl, normalizeSiteUrl } from '../../utils/seo'
import { createError } from 'h3'

interface ProductPage {
  records: Array<{ slug: string }>
  page: number
  totalPages: number
}

type CatalogFetcher = <T>(url: string, options: { query: { page: number, size: number } }) => Promise<T>

const PUBLIC_PATHS = ['/', '/products', '/about', '/contact', '/privacy', '/cookies', '/terms']

/** 目录分页大小锁定为后端允许的最大值 48，直到消费完响应声明的全部页。 */
export async function fetchPublishedProductSlugs(fetcher: CatalogFetcher, apiBaseInternal: string): Promise<string[]> {
  const slugs: string[] = []
  let page = 0
  let totalPages = 1
  while (page < totalPages) {
    const response = await fetcher<ProductPage>(`${apiBaseInternal.replace(/\/$/, '')}/products`, {
      query: { page, size: 48 }
    })
    response.records.forEach(product => slugs.push(product.slug))
    totalPages = Math.max(0, response.totalPages)
    page += 1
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
  const urls = [
    ...PUBLIC_PATHS.map(path => buildCanonicalUrl(normalizedSiteUrl, path)),
    ...productSlugs.map(slug => buildCanonicalUrl(normalizedSiteUrl, `/products/${encodeURIComponent(slug)}`))
  ]
  const entries = [...new Set(urls)].map(url => `  <url><loc>${escapeXml(url)}</loc></url>`).join('\n')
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
