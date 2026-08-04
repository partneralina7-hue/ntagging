import { describe, expect, it, vi } from 'vitest'

import { buildCanonicalUrl, buildProductJsonLd, normalizeSiteUrl } from '../utils/seo'
import { buildRobotsText } from '../server/utils/robots'
import { buildSitemapXml, fetchPublishedProductSlugs, loadSitemapXml } from '../server/utils/sitemap'

describe('SEO 服务端输出', () => {
  it('规范化站点地址并构造不携带查询串的 canonical', () => {
    expect(normalizeSiteUrl('https://ntagging.test///')).toBe('https://ntagging.test')
    expect(normalizeSiteUrl('javascript:alert(1)')).toBe('http://localhost:3000')
    expect(buildCanonicalUrl('https://ntagging.test/', '/products/rfid-tag?from=ad')).toBe('https://ntagging.test/products/rfid-tag')
  })

  it('Product JSON-LD 只包含已确认字段并安全转义小于号', () => {
    const json = buildProductJsonLd('https://ntagging.test', {
      name: 'RFID <Tag>', description: 'A <configurable> tag', sku: 'RF-1',
      categoryName: 'RFID Products', mainImageUrl: '/uploads/tag.webp', slug: 'rfid-tag'
    })
    expect(json).toContain('\\u003cTag>')
    expect(JSON.parse(json.replaceAll('\\u003c', '<'))).toMatchObject({
      '@context': 'https://schema.org', '@type': 'Product', sku: 'RF-1', brand: { '@type': 'Brand', name: 'ntagging' }
    })
    expect(json).not.toMatch(/offers|price|review|rating|inventory/i)
  })

  it('Sitemap 以每页 48 条迭代全部公开商品并转义 XML', async () => {
    const fetcher = vi.fn()
      .mockResolvedValueOnce({ records: [{ slug: 'tag&one' }], page: 0, totalPages: 2 })
      .mockResolvedValueOnce({ records: [{ slug: 'tag two' }], page: 1, totalPages: 2 })

    const slugs = await fetchPublishedProductSlugs(fetcher, 'http://backend.internal/api')
    expect(fetcher).toHaveBeenNthCalledWith(1, 'http://backend.internal/api/products', { query: { page: 0, size: 48 } })
    expect(fetcher).toHaveBeenNthCalledWith(2, 'http://backend.internal/api/products', { query: { page: 1, size: 48 } })
    const xml = buildSitemapXml('https://ntagging.test', slugs)
    expect(xml).toContain('https://ntagging.test/products/tag%26one')
    expect(xml).toContain('https://ntagging.test/products/tag%20two')
    expect(xml).toContain('https://ntagging.test/privacy')
  })

  it('目录 API 失败直接拒绝，不能生成伪装成功的空商品 Sitemap', async () => {
    const fetcher = vi.fn().mockRejectedValue(new Error('catalog unavailable'))
    await expect(fetchPublishedProductSlugs(fetcher, 'http://backend.internal/api')).rejects.toThrow('catalog unavailable')
    await expect(loadSitemapXml(fetcher, 'http://backend.internal/api', 'https://ntagging.test'))
      .rejects.toMatchObject({ statusCode: 503 })
  })

  it('robots 允许公共站点、禁止后台与 API，并引用同源 Sitemap', () => {
    const robots = buildRobotsText('https://ntagging.test')
    expect(robots).toContain('Disallow: /admin/')
    expect(robots).toContain('Disallow: /api/')
    expect(robots).toContain('Sitemap: https://ntagging.test/sitemap.xml')
  })
})
