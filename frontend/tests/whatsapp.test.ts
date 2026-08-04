import { describe, expect, it } from 'vitest'

import { buildWhatsAppUrl } from '../composables/useContact'

describe('buildWhatsAppUrl', () => {
  it('为通用采购询盘生成规范化号码和英文消息', () => {
    const url = new URL(buildWhatsAppUrl())

    expect(`${url.origin}${url.pathname}`).toBe('https://api.whatsapp.com/send')
    expect(url.searchParams.get('phone')).toBe('8618175653911')
    expect(url.searchParams.get('text')).toBe(
      'Hello ntagging, I would like to discuss a product sourcing inquiry.'
    )
  })

  it('在商品询盘中包含商品名称、SKU 与绝对页面 URL', () => {
    const pageUrl = 'https://ntagging.com/products/rfid-tag?source=web#details'
    const url = new URL(buildWhatsAppUrl({
      productName: 'RFID Tag & Label +',
      sku: 'RFID?100#A',
      pageUrl
    }))

    expect(url.searchParams.get('text')).toBe(
      `Hello ntagging, I am interested in RFID Tag & Label + (SKU: RFID?100#A). Page: ${pageUrl}`
    )
    expect(url.searchParams.getAll('phone')).toEqual(['8618175653911'])
    expect(url.searchParams.getAll('text')).toHaveLength(1)
  })
})
