/** 公开站点地址只接受绝对 HTTP(S) URL，并统一去掉尾部斜杠。 */
export function normalizeSiteUrl(value: string | undefined): string {
  try {
    const parsed = new URL(value || 'http://localhost:3000')
    if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') return 'http://localhost:3000'
    parsed.hash = ''
    parsed.search = ''
    return parsed.toString().replace(/\/+$/, '')
  } catch {
    return 'http://localhost:3000'
  }
}

/** Canonical 只保留站内路径，查询条件与片段不作为独立可索引页面。 */
export function buildCanonicalUrl(siteUrl: string, path: string): string {
  const cleanPath = String(path || '/').split(/[?#]/, 1)[0] || '/'
  return new URL(cleanPath.startsWith('/') ? cleanPath : `/${cleanPath}`, `${normalizeSiteUrl(siteUrl)}/`).toString()
}

interface ProductJsonLdInput {
  name: string
  description: string
  sku: string
  categoryName: string
  mainImageUrl: string
  slug: string
}

/** 结构化数据严格限制为已发布商品已有字段，避免向搜索引擎声明价格、库存或评价。 */
export function buildProductJsonLd(siteUrl: string, product: ProductJsonLdInput): string {
  const canonicalSiteUrl = normalizeSiteUrl(siteUrl)
  const payload = {
    '@context': 'https://schema.org',
    '@type': 'Product',
    name: product.name,
    description: product.description,
    sku: product.sku,
    brand: { '@type': 'Brand', name: 'ntagging' },
    category: product.categoryName,
    image: product.mainImageUrl ? new URL(product.mainImageUrl, `${canonicalSiteUrl}/`).toString() : undefined,
    url: buildCanonicalUrl(canonicalSiteUrl, `/products/${encodeURIComponent(product.slug)}`)
  }
  // 防止商品文本中的“<”提前结束 script 标签；JSON 解析后的业务值保持不变。
  return JSON.stringify(payload).replace(/</g, '\\u003c')
}
