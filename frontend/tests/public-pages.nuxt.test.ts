// @vitest-environment nuxt
import { mockNuxtImport, mountSuspended } from '@nuxt/test-utils/runtime'
import { clearNuxtData } from '#app'
import { enableAutoUnmount, flushPromises } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import HomePage from '../pages/index.vue'
import ProductsPage from '../pages/products/index.vue'
import ProductDetailPage from '../pages/products/[slug].vue'
import AboutPage from '../pages/about.vue'
import ContactPage from '../pages/contact.vue'
import { toProductRouteError } from '../utils/productPageError'

const { routeState } = vi.hoisted(() => ({
  routeState: {
    query: {} as Record<string, string>,
    params: {} as Record<string, string>,
    fullPath: '/'
  }
}))

mockNuxtImport('useRoute', () => () => routeState)
mockNuxtImport('useRuntimeConfig', () => () => ({
  public: { apiBase: '/api', siteUrl: 'https://public.ntagging.test' },
  apiBaseInternal: 'http://backend.internal/api'
}))

const getCategories = vi.fn()
const getProducts = vi.fn()
const getProduct = vi.fn()
const submitInquiry = vi.fn()

vi.mock('../services/catalog', async (importOriginal) => {
  const original = await importOriginal<typeof import('../services/catalog')>()
  return {
    ...original,
    useCatalogService: () => ({ getCategories, getProducts, getProduct, submitInquiry })
  }
})

const categories = [
  { id: '1', parentId: null, name: 'RFID / NFC Tags & Cards', slug: 'rfid-nfc-tags-cards', sortOrder: 1 },
  { id: '2', parentId: null, name: 'RFID Products', slug: 'rfid-products', sortOrder: 2 },
  { id: '3', parentId: null, name: 'Wristbands', slug: 'wristbands', sortOrder: 3 }
]
const product = {
  id: '9007199254740993', categoryId: '2', categoryName: 'RFID Products', categorySlug: 'rfid-products',
  sku: 'RF-101', name: 'RFID Project Tag', slug: 'rfid-project-tag',
  summary: 'Configurable identification for project discussions.', mainImageUrl: '/uploads/rfid.webp',
  applications: ['Access Control'], featured: true
}
const page = { records: [product], total: 1, page: 0, size: 12, totalPages: 1 }

enableAutoUnmount(afterEach)

describe('英文公共页面', () => {
  beforeEach(async () => {
    clearNuxtData()
    getCategories.mockReset().mockResolvedValue(categories)
    getProducts.mockReset().mockResolvedValue(page)
    getProduct.mockReset().mockResolvedValue({
      ...product,
      description: 'A configurable RFID product for project-specific discussions.',
      galleryImages: ['/uploads/rfid-side.webp'],
      features: ['Configurable project requirements', 'Multiple application contexts'],
      specifications: { Frequency: '13.56 MHz', Material: 'Project dependent' },
      documentUrl: '/uploads/rfid-project-tag.pdf',
      seoTitle: 'RFID Project Tag', seoDescription: 'Discuss your RFID project requirements.'
    })
    submitInquiry.mockReset()
    routeState.query = {}
    routeState.params = {}
    routeState.fullPath = '/'
  })

  it('首页具有唯一 H1、三类产品入口、推荐商品和采购沟通流程', async () => {
    const wrapper = await mountSuspended(HomePage)

    expect(wrapper.findAll('h1')).toHaveLength(1)
    expect(wrapper.get('h1').text()).toContain('RFID / NFC Tags & Cards & Wristbands')
    expect(wrapper.get('h1').text()).not.toContain('Electronic Tags')
    expect(wrapper.text()).toContain('Explore product categories')
    expect(wrapper.text()).toContain('Featured products')
    expect(wrapper.text()).toContain('Share your requirements')
    expect(wrapper.findAll('a[href^="/products?category="]')).toHaveLength(3)
    expect(getProducts).toHaveBeenCalledWith({ page: 0, size: 8 })
  })

  it('产品页从 URL 读取组合筛选并显示目录数据与分页', async () => {
    routeState.query = { category: 'rfid-products', keyword: 'tag + sensor', application: 'Access & Events', page: '2' }
    routeState.fullPath = '/products?category=rfid-products&keyword=tag%20%2B%20sensor&application=Access%20%26%20Events&page=2'
    getProducts.mockResolvedValue({ ...page, page: 1, totalPages: 3 })
    const wrapper = await mountSuspended(ProductsPage)

    expect(wrapper.findAll('h1')).toHaveLength(1)
    expect(getProducts).toHaveBeenCalledWith({
      category: 'rfid-products', keyword: 'tag + sensor', application: 'Access & Events', page: 1, size: 12
    })
    expect(wrapper.text()).toContain('RFID Project Tag')
    expect(wrapper.get('[aria-label="Product pagination"]').text()).toContain('Page 2 of 3')
  })

  it('产品 API 失败显示英文错误与 Retry，不能伪装成空目录', async () => {
    routeState.fullPath = '/products'
    getProducts.mockRejectedValueOnce(new Error('network unavailable')).mockResolvedValueOnce(page)
    const wrapper = await mountSuspended(ProductsPage)

    expect(wrapper.get('[role="alert"]').text()).toContain('could not load products')
    expect(wrapper.get('[role="alert"]').text()).not.toContain('No products')
    expect(wrapper.get('.error-state button').text()).toContain('Retry')
  })

  it('分类 API 失败显示独立错误和 Retry，同时保留已加载的商品', async () => {
    routeState.fullPath = '/products'
    getCategories.mockRejectedValueOnce(new Error('category network unavailable')).mockResolvedValueOnce(categories)
    const wrapper = await mountSuspended(ProductsPage)

    expect(wrapper.text()).toContain('RFID Project Tag')
    expect(wrapper.get('[data-testid="category-error"][role="alert"]').text()).toContain('could not load product categories')
    expect(wrapper.get('[data-testid="category-error"] button').text()).toBe('Retry categories')

    await wrapper.get('[data-testid="category-error"] button').trigger('click')
    await flushPromises()
    expect(wrapper.find('[data-testid="category-error"]').exists()).toBe(false)
    expect(wrapper.get('#product-category').text()).toContain('RFID Products')
  })

  it('空目录显示真实空状态与联系入口且不硬编码商品', async () => {
    routeState.fullPath = '/products'
    getProducts.mockResolvedValue({ records: [], total: 0, page: 0, size: 12, totalPages: 0 })
    const wrapper = await mountSuspended(ProductsPage)

    expect(wrapper.text()).toContain('No products match your current filters')
    expect(wrapper.get('a[href="/contact"]').text()).toContain('Tell us what you need')
  })

  it('详情页展示完整真实字段、相关推荐、PDF、WhatsApp 与询盘表单', async () => {
    routeState.params = { slug: 'rfid-project-tag' }
    routeState.fullPath = '/products/rfid-project-tag'
    getProducts.mockResolvedValue({
      records: [product, { ...product, id: '9007199254740994', sku: 'RF-102', name: 'RFID Related Tag', slug: 'rfid-related-tag' }],
      total: 2, page: 0, size: 4, totalPages: 1
    })
    const wrapper = await mountSuspended(ProductDetailPage)

    expect(wrapper.findAll('h1')).toHaveLength(1)
    expect(wrapper.get('h1').text()).toBe('RFID Project Tag')
    expect(wrapper.get('img[alt="RFID Project Tag"]').attributes('src')).toBe('/uploads/rfid.webp')
    expect(wrapper.text()).toContain('Frequency')
    expect(wrapper.text()).toContain('13.56 MHz')
    expect(wrapper.text()).toContain('Related products')
    expect(wrapper.get('a[href="/uploads/rfid-project-tag.pdf"]').attributes('target')).toBe('_blank')
    const whatsapp = new URL(wrapper.get('a[data-testid="product-whatsapp"]').attributes('href'))
    expect(whatsapp.searchParams.get('text')).toContain('RFID Project Tag (SKU: RF-101)')
    expect(whatsapp.searchParams.get('text')).toContain(
      'https://public.ntagging.test/products/rfid-project-tag'
    )
    expect(whatsapp.searchParams.get('text')).not.toContain('http://localhost')
    expect(wrapper.text()).not.toMatch(/\$|add to cart|buy now/i)
  })

  it('相关推荐 API 失败显示独立错误并可重试，不隐藏主商品', async () => {
    routeState.params = { slug: 'rfid-project-tag' }
    routeState.fullPath = '/products/rfid-project-tag'
    getProducts.mockRejectedValueOnce(new Error('related network unavailable')).mockResolvedValueOnce({
      records: [{ ...product, id: '9007199254740994', name: 'RFID Related Tag', slug: 'rfid-related-tag' }],
      total: 1, page: 0, size: 4, totalPages: 1
    })
    const wrapper = await mountSuspended(ProductDetailPage)

    expect(wrapper.get('h1').text()).toBe('RFID Project Tag')
    expect(wrapper.get('[data-testid="related-error"][role="alert"]').text()).toContain('could not load related products')
    await wrapper.get('[data-testid="related-error"] button').trigger('click')
    await flushPromises()
    expect(wrapper.find('[data-testid="related-error"]').exists()).toBe(false)
    expect(wrapper.text()).toContain('RFID Related Tag')
  })

  it('商品详情 setup 边界只把后端 404 转换为真实 Nuxt 404 错误', () => {
    expect(toProductRouteError({ statusCode: 404, message: 'Not Found' })).toMatchObject({
      statusCode: 404,
      statusMessage: 'Product not found'
    })
    expect(toProductRouteError({ statusCode: 503, message: 'Unavailable' })).toBeNull()
  })

  it('商品详情 5xx 保留可恢复错误和 Retry，且不暗示商品已下架', async () => {
    routeState.params = { slug: 'rfid-project-tag' }
    routeState.fullPath = '/products/rfid-project-tag'
    getProduct.mockRejectedValue({ statusCode: 503, message: 'Unavailable' })
    const wrapper = await mountSuspended(ProductDetailPage)

    const errorState = wrapper.get('[data-testid="product-error"][role="alert"]')
    expect(errorState.text()).toContain('temporarily unable to load this product')
    expect(errorState.text()).not.toMatch(/no longer|unpublished|removed/i)
    expect(errorState.get('button').text()).toBe('Retry')
  })

  it('About 只陈述已确认范围，不出现工厂、认证或未经确认数字', async () => {
    const wrapper = await mountSuspended(AboutPage)

    expect(wrapper.findAll('h1')).toHaveLength(1)
    expect(wrapper.text()).toContain('international B2B buyers')
    expect(wrapper.text()).toContain('RFID / NFC Tags & Cards & Wristbands')
    expect(wrapper.text()).not.toContain('Electronic Tags')
    expect(wrapper.text()).not.toMatch(/factory|certified|years|clients|capacity|ISO|\d{3,}/i)
  })

  it('Contact 展示固定邮箱、通用 WhatsApp 与带关联标签的询盘表单', async () => {
    const wrapper = await mountSuspended(ContactPage)

    expect(wrapper.findAll('h1')).toHaveLength(1)
    expect(wrapper.get('a[href="mailto:info@ntagging.com"]').text()).toContain('info@ntagging.com')
    expect(wrapper.get('a[href^="https://api.whatsapp.com/send"]').text()).toContain('WhatsApp')
    expect(wrapper.get('label[for="inquiry-message"]').text()).toContain('Message')
  })
})
