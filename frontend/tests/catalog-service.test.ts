import { describe, expect, it, vi } from 'vitest'

import { createCatalogService } from '../services/catalog'

describe('公共目录服务', () => {
  it('用 URLSearchParams 传递已编码的组合筛选条件', async () => {
    const fetcher = vi.fn().mockResolvedValue({ records: [], total: 0, page: 1, size: 12, totalPages: 0 })
    const catalog = createCatalogService(fetcher, 'https://api.ntagging.test/api')

    await catalog.getProducts({
      category: 'rfid & labels',
      keyword: 'tag + sensor?',
      application: 'events # access',
      page: 1,
      size: 12
    })

    expect(fetcher).toHaveBeenCalledOnce()
    expect(fetcher).toHaveBeenCalledWith('/products', expect.objectContaining({
      baseURL: 'https://api.ntagging.test/api',
      method: 'GET',
      query: expect.any(URLSearchParams)
    }))
    const query = fetcher.mock.calls[0]?.[1]?.query as URLSearchParams
    expect(query.get('category')).toBe('rfid & labels')
    expect(query.get('keyword')).toBe('tag + sensor?')
    expect(query.get('application')).toBe('events # access')
    expect(query.get('page')).toBe('1')
    expect(query.get('size')).toBe('12')
  })

  it('提交询盘时使用固定路径和完整请求体', async () => {
    const response = { publicNumber: 'INQ-ABC123', message: 'Thank you. We will contact you shortly.' }
    const fetcher = vi.fn().mockResolvedValue(response)
    const catalog = createCatalogService(fetcher, '/api')
    const body = {
      productId: '9007199254740993',
      name: 'Taylor',
      company: 'Example Buyer',
      country: 'United States',
      email: 'buyer@example.com',
      phone: '+1 555 0100',
      quantity: '10,000',
      message: 'Please quote this project.',
      website: ''
    }

    await expect(catalog.submitInquiry(body)).resolves.toEqual(response)
    expect(fetcher).toHaveBeenCalledWith('/inquiries', {
      baseURL: '/api',
      method: 'POST',
      body
    })
  })
})
