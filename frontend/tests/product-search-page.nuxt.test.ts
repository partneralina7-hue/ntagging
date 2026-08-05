// @vitest-environment nuxt
import { clearNuxtData } from '#app'
import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import ProductsPage from '../pages/products/index.vue'

const getCategories = vi.fn()
const getProducts = vi.fn()

vi.mock('../services/catalog', async (importOriginal) => {
  const original = await importOriginal<typeof import('../services/catalog')>()
  return {
    ...original,
    useCatalogService: () => ({ getCategories, getProducts })
  }
})

const baseProduct = {
  id: '1', categoryId: '1', categoryName: 'RFID Products', categorySlug: 'rfid-products',
  sku: 'ESL-101', name: 'Electronic Shelf Label', slug: 'electronic-shelf-label',
  summary: 'Shelf label.', mainImageUrl: null, applications: ['Retail'], featured: true
}
const uhfProduct = {
  ...baseProduct, id: '2', sku: 'UHF-101', name: 'UHF RFID Label', slug: 'uhf-rfid-label'
}

describe('商品页搜索交互', () => {
  beforeEach(() => {
    clearNuxtData()
    getCategories.mockReset().mockResolvedValue([])
    getProducts.mockReset().mockImplementation(async (filters) => {
      const records = filters.keyword === 'UHF' ? [uhfProduct] : [baseProduct, uhfProduct]
      return { records, total: records.length, page: 0, size: 12, totalPages: 1 }
    })
  })

  it('提交关键词后更新 URL、重新请求并只渲染匹配商品', async () => {
    const wrapper = await mountSuspended(ProductsPage, { route: '/products' })
    expect(wrapper.text()).toContain('Electronic Shelf Label')

    await wrapper.get('#product-keyword').setValue('UHF')
    await wrapper.get('.product-filters').trigger('submit')
    await flushPromises()

    await vi.waitFor(() => {
      expect(getProducts).toHaveBeenLastCalledWith({
        category: '', keyword: 'UHF', application: '', page: 0, size: 12
      })
      expect(wrapper.text()).toContain('UHF RFID Label')
      expect(wrapper.text()).not.toContain('Electronic Shelf Label')
    })
  })
})
