import { describe, expect, it, vi } from 'vitest'

import { buildCanonicalUrl, buildProductJsonLd, normalizeSiteUrl } from '../utils/seo'
import { buildRobotsText } from '../server/utils/robots'
import { buildSitemapXml, fetchPublishedProductSlugs, loadSitemapXml } from '../server/utils/sitemap'

function productRecords(start: number, count: number): Array<{ slug: string }> {
  return Array.from({ length: count }, (_, index) => ({ slug: `tag-${start + index}` }))
}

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
    const firstPage = productRecords(0, 48)
    firstPage[0] = { slug: 'tag&one' }
    const fetcher = vi.fn()
      .mockResolvedValueOnce({ records: firstPage, total: 49, page: 0, size: 48, totalPages: 2 })
      .mockResolvedValueOnce({ records: [{ slug: 'tag two' }], total: 49, page: 1, size: 48, totalPages: 2 })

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

  it.each([
    ['非对象响应', null],
    ['非数组 records', { records: null, total: 0, page: 0, size: 48, totalPages: 0 }],
    ['非整数页码', { records: [], total: 0, page: 0.5, size: 48, totalPages: 0 }],
    ['NaN 总页数', { records: [], total: 0, page: 0, size: 48, totalPages: Number.NaN }],
    ['负数总页数', { records: [], total: 0, page: 0, size: 48, totalPages: -1 }],
    ['超过 1000 页', { records: productRecords(0, 48), total: 48_048, page: 0, size: 48, totalPages: 1001 }],
    ['单页超过 48 条', { records: productRecords(0, 49), total: 49, page: 0, size: 48, totalPages: 2 }],
    ['空 slug', { records: [{ slug: '' }], total: 1, page: 0, size: 48, totalPages: 1 }],
    ['NaN total', { records: [], total: Number.NaN, page: 0, size: 48, totalPages: 0 }],
    ['负数 total', { records: [], total: -1, page: 0, size: 48, totalPages: 0 }],
    ['非安全整数 total', { records: [], total: Number.MAX_SAFE_INTEGER + 1, page: 0, size: 48, totalPages: 0 }],
    ['错误 size', { records: [{ slug: 'one' }], total: 1, page: 0, size: 24, totalPages: 1 }],
    ['totalPages 与 total 不匹配', { records: productRecords(0, 48), total: 49, page: 0, size: 48, totalPages: 1 }]
  ])('Sitemap 对 %s 返回 503', async (_label, response) => {
    const fetcher = vi.fn().mockResolvedValue(response)
    await expect(loadSitemapXml(fetcher, 'http://backend.internal/api', 'https://ntagging.test'))
      .rejects.toMatchObject({ statusCode: 503 })
  })

  it('Sitemap 拒绝停滞页码与分页期间变化的总页数', async () => {
    const firstPage = productRecords(0, 48)
    const stalledFetcher = vi.fn()
      .mockResolvedValueOnce({ records: firstPage, total: 49, page: 0, size: 48, totalPages: 2 })
      .mockResolvedValueOnce({ records: [{ slug: 'last' }], total: 49, page: 0, size: 48, totalPages: 2 })
    await expect(loadSitemapXml(stalledFetcher, 'http://backend.internal/api', 'https://ntagging.test'))
      .rejects.toMatchObject({ statusCode: 503 })

    const changedTotalFetcher = vi.fn()
      .mockResolvedValueOnce({ records: firstPage, total: 49, page: 0, size: 48, totalPages: 2 })
      .mockResolvedValueOnce({ records: [{ slug: 'last' }], total: 49, page: 1, size: 48, totalPages: 3 })
    await expect(loadSitemapXml(changedTotalFetcher, 'http://backend.internal/api', 'https://ntagging.test'))
      .rejects.toMatchObject({ statusCode: 503 })
  })

  it('Sitemap 拒绝总页数不变时 total 或 size 在遍历中变化', async () => {
    const firstPage = productRecords(0, 48)
    const changedTotalFetcher = vi.fn()
      .mockResolvedValueOnce({ records: firstPage, total: 49, page: 0, size: 48, totalPages: 2 })
      .mockResolvedValueOnce({ records: productRecords(48, 2), total: 50, page: 1, size: 48, totalPages: 2 })
    await expect(loadSitemapXml(changedTotalFetcher, 'http://backend.internal/api', 'https://ntagging.test'))
      .rejects.toMatchObject({ statusCode: 503 })

    const changedSizeFetcher = vi.fn()
      .mockResolvedValueOnce({ records: firstPage, total: 49, page: 0, size: 48, totalPages: 2 })
      .mockResolvedValueOnce({ records: [{ slug: 'last' }], total: 49, page: 1, size: 24, totalPages: 2 })
    await expect(loadSitemapXml(changedSizeFetcher, 'http://backend.internal/api', 'https://ntagging.test'))
      .rejects.toMatchObject({ statusCode: 503 })
  })

  it.each([
    ['非末页缺失记录', productRecords(0, 47), productRecords(47, 2)],
    ['末页缺失记录', productRecords(0, 48), []],
    ['末页记录过多', productRecords(0, 48), productRecords(48, 2)]
  ])('Sitemap 拒绝%s', async (_label, firstPage, lastPage) => {
    const fetcher = vi.fn()
      .mockResolvedValueOnce({ records: firstPage, total: 49, page: 0, size: 48, totalPages: 2 })
      .mockResolvedValueOnce({ records: lastPage, total: 49, page: 1, size: 48, totalPages: 2 })
    await expect(loadSitemapXml(fetcher, 'http://backend.internal/api', 'https://ntagging.test'))
      .rejects.toMatchObject({ statusCode: 503 })
  })

  it('Sitemap 拒绝跨页重复 slug', async () => {
    const fetcher = vi.fn()
      .mockResolvedValueOnce({ records: productRecords(0, 48), total: 49, page: 0, size: 48, totalPages: 2 })
      .mockResolvedValueOnce({ records: [{ slug: 'tag-0' }], total: 49, page: 1, size: 48, totalPages: 2 })
    await expect(loadSitemapXml(fetcher, 'http://backend.internal/api', 'https://ntagging.test'))
      .rejects.toMatchObject({ statusCode: 503 })
  })

  it('Sitemap 接受 total 为零且 records 为空的单次响应', async () => {
    const fetcher = vi.fn().mockResolvedValue({ records: [], total: 0, page: 0, size: 48, totalPages: 0 })
    await expect(fetchPublishedProductSlugs(fetcher, 'http://backend.internal/api')).resolves.toEqual([])
    expect(fetcher).toHaveBeenCalledOnce()
  })

  it('Sitemap 拒绝超过协议 50000 URL 上限的输出', () => {
    const slugs = Array.from({ length: 50_000 }, (_, index) => `tag-${index}`)
    expect(() => buildSitemapXml('https://ntagging.test', slugs)).toThrow()
  })

  it('robots 允许公共站点、禁止后台与 API，并引用同源 Sitemap', () => {
    const robots = buildRobotsText('https://ntagging.test')
    const lines = robots.split('\n')
    expect(lines).toContain('Disallow: /admin')
    expect(lines).toContain('Disallow: /admin/')
    expect(robots).toContain('Disallow: /api/')
    expect(robots).toContain('Sitemap: https://ntagging.test/sitemap.xml')
  })
})
